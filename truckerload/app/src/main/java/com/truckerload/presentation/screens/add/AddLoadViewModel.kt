package com.truckerload.presentation.screens.add
import android.app.Application
import android.database.sqlite.SQLiteException
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.truckerload.data.repository.AiRepository
import com.truckerload.data.repository.LoadRepository
import com.truckerload.data.repository.ScanRepository
import com.truckerload.domain.model.EquipmentType
import com.truckerload.domain.model.Load
import com.truckerload.domain.model.normalizeTripId
import com.truckerload.domain.parser.LoadPickupDate
import com.truckerload.domain.parser.ManualLoadFactory
import com.truckerload.domain.parser.PasteParseGap
import com.truckerload.domain.parser.PasteParseHint
import com.truckerload.sync.LoadAlarmPlanner
import com.truckerload.sync.LoadAlarmScheduleResult
import com.truckerload.sync.LoadAlarmScheduler
import com.truckerload.sync.LoadAlarmStore
import com.truckerload.sync.telegram.UserBrokerTemplateStore
import com.truckerload.utils.LoadDateRepair
import com.truckerload.utils.LoadDocumentTextExtractor
import com.truckerload.utils.getFirstPickUpMillis
import com.truckerload.utils.withReportingWeek
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class AddLoadViewModel @Inject constructor(
    application: Application,
    private val loadRepository: LoadRepository,
    private val aiRepository: AiRepository,
    private val savedStateHandle: SavedStateHandle,
    private val scanRepository: ScanRepository? = null,
) : AndroidViewModel(application) {

    private val sourceDocument = LoadSourceDocument(application)

    private val rawDraft = AddLoadRawDraftStore(application.cacheDir, savedStateHandle)
    private val background = AddLoadBackgroundWork(aiRepository)
    private var pendingTripUpdate: Load? = null
    private var rawWriteJob: Job? = null

    private val _uiState = MutableStateFlow(
        AddLoadUiState(
            rawText = AddLoadInputPrep.cap(rawDraft.restore()),
            // Always open on the manual form. A restored paste stays in rawText
            // until the driver chooses Paste; inferring Paste from leftover text
            // was opening this screen on the paste field.
            mode = AddLoadInputMode.MANUAL,
            manual = ManualLoadFields(date = todayIso()),
        ),
    )
    val uiState: StateFlow<AddLoadUiState> = _uiState.asStateFlow()

    private var previewJob: Job? = null
    private var previewGeneration = 0

    init {
        val restored = _uiState.value.rawText
        if (!rawDraft.isSynced(restored)) {
            if (restored.isEmpty()) rawDraft.clear() else rememberRaw(restored)
        }
        _uiState.update { captureBaseline(it) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                UserBrokerTemplateStore.publish(getApplication())
            } finally {
                background.markTemplatesReady()
            }
        }
        if (restored.isNotBlank()) schedulePreview(restored)
    }

    private fun captureBaseline(state: AddLoadUiState): AddLoadUiState {
        val baseline = savedStateHandle.get<String>(KEY_DRAFT) ?: state.draftSignature().also {
            savedStateHandle[KEY_DRAFT] = it
        }
        return state.copy(draftBaseline = baseline)
    }

    fun setEquipmentType(type: EquipmentType?) {
        _uiState.update { it.copy(equipmentType = type) }
    }

    fun setMode(mode: AddLoadInputMode) {
        _uiState.update { it.copy(mode = mode, error = null) }
    }

    fun setRawText(value: String) {
        val text = AddLoadInputPrep.cap(value)
        rememberRaw(text)
        _uiState.update {
            it.copy(
                rawText = text,
                error = null,
                previewLoad = null,
                previewHint = null,
                isParsingPreview = text.isNotBlank(),
            )
        }
        schedulePreview(text)
    }

    private fun rememberRaw(text: String) {
        val generation = rawDraft.stage(text)
        rawWriteJob?.cancel()
        rawWriteJob = viewModelScope.launch(Dispatchers.IO) {
            rawDraft.writeIfCurrent(generation, text)
        }
    }

    fun setManualTripId(value: String) = updateManual { it.copy(tripId = value) }
    fun setManualDate(value: String) = updateManual { it.copy(date = value) }
    fun setManualRate(value: String) = updateManual { it.copy(rate = value) }
    fun setManualMiles(value: String) = updateManual { it.copy(miles = value) }

    fun setManualDeadhead(value: String) = updateManual { it.copy(deadhead = value) }

    fun setManualBooking(value: BookingText) = updateManual { it.copy(booking = value) }
    fun setManualPoint(index: Int, value: String) = updateManual { it.withPoint(index, value) }
    fun addManualPoint() = updateManual { it.addPoint() }
    fun removeManualPoint(index: Int) = updateManual { it.removePoint(index) }
    fun toggleManualPointType(index: Int) = updateManual { it.toggleType(index) }

    fun importDocument(uri: Uri, mimeType: String?) {
        if (_uiState.value.isExtractingDocument) return
        rawWriteJob?.cancel()
        rawDraft.clear()
        val name = uri.lastPathSegment?.substringAfterLast('/') ?: mimeType
        val blank = ManualLoadFields(date = todayIso())
        sourceDocument.stage(uri, mimeType, name)
        _uiState.update {
            it.copy(
                isExtractingDocument = true,
                documentName = name,
                rawText = "",
                manual = blank,
                previewLoad = null,
                previewHint = null,
                error = null,
                completeness = null,
                review = null,
                confirmIncomplete = null,
            )
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                LoadDocumentTextExtractor(getApplication()).extract(uri, mimeType)
            }
            if (result.isSuccess) {
                applyDocumentText(result.getOrThrow(), name)
            } else {
                _uiState.update {
                    it.copy(
                        error = getApplication<Application>().getString(
                            com.truckerload.R.string.add_load_document_failed,
                        ),
                    )
                }
            }
            _uiState.update { it.copy(isExtractingDocument = false) }
        }
    }

    @Suppress("MaxLineLength")
    fun save(parseFailedFallback: String, saveErrorFormatter: (String) -> String, onOptimisticInsert: ((Load) -> Unit)?) {
        // FIX: atomic isSaving gate — two taps were able to insert two loads
        var accepted = false
        _uiState.update { state ->
            if (state.isSaving || state.existingTripId != null) return@update state
            accepted = true
            state.copy(isSaving = true, error = null)
        }
        if (!accepted) return
        if (_uiState.value.mode == AddLoadInputMode.MANUAL ||
            _uiState.value.mode == AddLoadInputMode.DOCUMENT
        ) {
            saveManual(saveErrorFormatter, onOptimisticInsert)
            return
        }
        saveParsed(parseFailedFallback, saveErrorFormatter, onOptimisticInsert)
    }

    fun clearSaved() {
        _uiState.update { it.copy(savedLoad = null, alarmPrompt = null) }
    }

    fun dismissAlarmPrompt() {
        _uiState.update { it.copy(alarmPrompt = null) }
    }

    fun showCustomAlarmPicker() {
        _uiState.update { state ->
            val prompt = state.alarmPrompt ?: return
            state.copy(alarmPrompt = prompt.copy(showCustomPicker = true, customError = null))
        }
    }

    fun hideCustomAlarmPicker() {
        _uiState.update { state ->
            val prompt = state.alarmPrompt ?: return
            state.copy(alarmPrompt = prompt.copy(showCustomPicker = false, customError = null))
        }
    }

    fun schedulePresetAlarm(preset: LoadAlarmPlanner.Preset): LoadAlarmScheduleResult {
        val prompt = _uiState.value.alarmPrompt ?: return LoadAlarmScheduleResult.REJECTED
        val triggerAt = LoadAlarmPlanner.triggerAt(prompt.pickupMillis, preset.hoursBefore)
        return scheduleAlarm(triggerAt)
    }

    fun scheduleCustomAlarm(triggerAtMillis: Long, invalidTimeMessage: String): LoadAlarmScheduleResult {
        val prompt = _uiState.value.alarmPrompt ?: return LoadAlarmScheduleResult.REJECTED
        val now = System.currentTimeMillis()
        val valid = LoadAlarmPlanner.isValidAlarmTime(triggerAtMillis, prompt.pickupMillis, now)
        if (!valid) {
            _uiState.update { it.copy(alarmPrompt = prompt.copy(customError = invalidTimeMessage)) }
        }
        return if (valid) scheduleAlarm(triggerAtMillis) else LoadAlarmScheduleResult.REJECTED
    }

    private suspend fun applyDocumentText(text: String, fileName: String? = null) {
        previewJob?.cancel()
        val prepared = background.extract(text, fileName)
        if (prepared == null) {
            rawWriteJob?.cancel()
            rawDraft.clear()
            _uiState.update {
                it.copy(
                    rawText = "",
                    isParsingPreview = false,
                    error = getApplication<Application>().getString(
                        com.truckerload.R.string.add_load_document_failed,
                    ),
                )
            }
            return
        }
        rememberRaw(prepared.text)
        val fallbackDate = _uiState.value.manual.date.ifBlank { todayIso() }
        val fields = ManualLoadFields.fromDraft(prepared.draft, fallbackDate)
        _uiState.update {
            it.copy(
                rawText = prepared.text,
                error = null,
                previewLoad = null,
                previewHint = null,
                isParsingPreview = false,
                manual = fields,
                completeness = fields.completeness(),
                review = prepared.review,
                confirmIncomplete = null,
                pickupOnlyDate = prepared.pickupOnlyDate,
            )
        }
    }

    private fun updateManual(transform: (ManualLoadFields) -> ManualLoadFields) {
        _uiState.update { state ->
            val manual = transform(state.manual)
            state.copy(
                manual = manual,
                error = null,
                completeness = if (state.completeness == null) null else manual.completeness(),
                review = state.review?.afterEdit(state.manual, manual),
                confirmIncomplete = null,
                pickupOnlyDate = state.pickupOnlyDate && manual.date == state.manual.date,
            )
        }
    }

    /** Saves a draft the driver acknowledged as incomplete. */
    fun confirmIncompleteSave(saveErrorFormatter: (String) -> String, onOptimisticInsert: ((Load) -> Unit)?) {
        if (_uiState.value.confirmIncomplete == null) return
        _uiState.update { it.copy(confirmIncomplete = null, isSaving = true, error = null) }
        saveManual(saveErrorFormatter, onOptimisticInsert, skipConfirmation = true)
    }

    fun dismissIncompleteConfirm() {
        _uiState.update { it.copy(confirmIncomplete = null, isSaving = false) }
    }

    fun confirmExistingTripUpdate(saveErrorFormatter: (String) -> String, onOptimisticInsert: ((Load) -> Unit)?) {
        val incoming = pendingTripUpdate ?: return
        if (_uiState.value.existingTripId == null) return
        pendingTripUpdate = null
        _uiState.update {
            it.copy(existingTripId = null, replaceExistingTrip = true, isSaving = true, error = null)
        }
        persistLoad(incoming, saveErrorFormatter, onOptimisticInsert)
    }

    fun dismissExistingTrip() {
        pendingTripUpdate = null
        _uiState.update { it.copy(existingTripId = null, replaceExistingTrip = false, isSaving = false) }
    }

    private fun schedulePreview(value: String) {
        previewJob?.cancel()
        if (value.isBlank()) {
            _uiState.update { it.copy(previewLoad = null, isParsingPreview = false, previewHint = null) }
            return
        }
        val generation = ++previewGeneration
        previewJob = viewModelScope.launch {
            delay(PREVIEW_DEBOUNCE_MS)
            if (generation != previewGeneration || _uiState.value.rawText != value) return@launch
            _uiState.update { it.copy(isParsingPreview = true, previewHint = null) }
            val parsed = background.parse(value)
            if (generation != previewGeneration || _uiState.value.rawText != value) return@launch
            parsed
                .onSuccess { load ->
                    _uiState.update {
                        it.copy(previewLoad = load, isParsingPreview = false, previewHint = null)
                    }
                }
                .onFailure {
                    // GB-137 area 1 #7: Paste on the Manual tab fills whatever was recognized.
                    if (fillManualFromPartial(value, generation)) return@launch
                    _uiState.update {
                        it.copy(
                            previewLoad = null,
                            isParsingPreview = false,
                            previewHint = if (value.length < MIN_PREVIEW_CHARS) {
                                null
                            } else {
                                getApplication<Application>().getString(previewHintRes(value))
                            },
                        )
                    }
                }
        }
    }

    private suspend fun fillManualFromPartial(value: String, generation: Int): Boolean {
        val prepared = if (_uiState.value.mode == AddLoadInputMode.MANUAL) background.extract(value) else null
        val stale = generation != previewGeneration || _uiState.value.rawText != value
        val usable = prepared?.takeUnless { stale || it.draft.isEmpty() }
        usable?.let { found -> _uiState.update { it.withReview(found, todayIso(), error = null) } }
        return usable != null
    }

    private fun saveManual(
        saveErrorFormatter: (String) -> String,
        onOptimisticInsert: ((Load) -> Unit)?,
        skipConfirmation: Boolean = false,
    ) {
        val fields = _uiState.value.manual
        val rate = fields.parsedRate() ?: 0.0
        // GB-137 area 1 #13: required-field errors show only under the fields, both at once.
        if (rate <= 0.0 || fields.filledPoints().isEmpty()) {
            _uiState.update {
                it.copy(
                    isSaving = false,
                    error = null,
                    showFieldErrors = true,
                    fieldErrorNonce = it.fieldErrorNonce + 1,
                    completeness = fields.completeness(),
                )
            }
            return
        }
        val completeness = fields.completeness()
        if (!skipConfirmation && completeness.needsConfirmation) {
            _uiState.update {
                it.copy(isSaving = false, confirmIncomplete = completeness, completeness = completeness)
            }
            return
        }
        persistLoad(
            ManualLoadFactory.build(
                tripId = fields.tripId,
                date = fields.date,
                rate = rate,
                miles = com.truckerload.domain.units.MeasurementUnits.storedDistance(fields.parsedMiles()),
                pointA = fields.pointA,
                pointB = fields.pointB,
                extraPoints = fields.extraPoints,
                equipmentType = _uiState.value.equipmentType,
                rawMessage = if (_uiState.value.mode == AddLoadInputMode.DOCUMENT) {
                    _uiState.value.rawText
                } else {
                    ""
                },
            ).withManualExtras(fields),
            saveErrorFormatter,
            onOptimisticInsert,
        )
    }

    @Suppress("MaxLineLength")
    private fun saveParsed(parseFailedFallback: String, saveErrorFormatter: (String) -> String, onOptimisticInsert: ((Load) -> Unit)?) {
        val text = _uiState.value.rawText
        if (text.isBlank()) {
            _uiState.update { it.copy(isSaving = false) }
            return
        }
        viewModelScope.launch {
            val cached = _uiState.value.previewLoad
            val parseResult = if (cached != null && cached.rawMessage == text) {
                Result.success(cached)
            } else {
                background.parse(text)
            }
            if (parseResult.isSuccess) {
                // GB-137 area 1 #8: the Paste tab runs the same review as an import before saving.
                val prepared = background.extract(text)
                if (prepared != null && needsReview(prepared)) {
                    showReview(prepared, com.truckerload.R.string.add_load_review_flags)
                } else {
                    persistLoad(parseResult.getOrThrow(), saveErrorFormatter, onOptimisticInsert)
                }
            } else {
                fallBackToReview(text, parseFailedFallback)
            }
        }
    }

    /** Unparsed paste is not an error: keep what was recognized and let the driver finish it. */
    private suspend fun fallBackToReview(text: String, parseFailedFallback: String) {
        val prepared = background.extract(text)?.takeUnless { it.draft.isEmpty() }
        if (prepared == null) {
            _uiState.update { it.copy(isSaving = false, error = parseFailedFallback) }
        } else {
            showReview(prepared, com.truckerload.R.string.add_load_review_needed)
        }
    }

    private fun showReview(prepared: PreparedLoadText, messageRes: Int) {
        _uiState.update { it.withReview(prepared, todayIso(), getApplication<Application>().getString(messageRes)) }
    }

    private fun persistLoad(load: Load, saveErrorFormatter: (String) -> String, onOptimisticInsert: ((Load) -> Unit)?) {
        viewModelScope.launch {
            try {
                val typed = withDocumentPickupDate(LoadDateRepair.ensureDate(load)).withReportingWeek()
                val existing = findExisting(typed.tripId)
                if (pauseForExistingTrip(existing, typed)) return@launch
                val persisted = storeResolvedLoad(existing, typed)
                onOptimisticInsert?.invoke(persisted)
                showSaved(persisted)
            } catch (e: SQLiteException) {
                failSave(saveErrorFormatter, e.message.orEmpty())
            } catch (e: IOException) {
                failSave(saveErrorFormatter, e.message.orEmpty())
            } catch (e: IllegalArgumentException) {
                failSave(saveErrorFormatter, e.message.orEmpty())
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalStateException) {
                failSave(saveErrorFormatter, e.message.orEmpty())
            }
        }
    }

    private suspend fun findExisting(tripId: String): Load? {
        val trimmed = tripId.trim()
        if (trimmed.isBlank()) return null
        return loadRepository.getByTripId(trimmed)
            ?: loadRepository.getByTripId(normalizeTripId(trimmed))
    }

    /** True when the driver must confirm before this Trip ID is overwritten. */
    private fun pauseForExistingTrip(existing: Load?, typed: Load): Boolean {
        val replacing = _uiState.value.replaceExistingTrip
        if (existing == null || replacing) {
            if (replacing) _uiState.update { it.copy(replaceExistingTrip = false) }
            return false
        }
        pendingTripUpdate = typed
        val label = existing.tripId.ifBlank { typed.tripId.trim() }
        _uiState.update { it.copy(isSaving = false, existingTripId = label) }
        return true
    }

    private suspend fun storeResolvedLoad(existing: Load?, typed: Load): Load {
        if (existing == null) {
            loadRepository.insertLoad(typed, reviveDeleted = true)
            return typed
        }
        val updated = mergeExistingTripLoad(existing, typed)
        loadRepository.updateLoad(updated)
        return updated
    }

    /** A rate con or BOL keeps the pickup date printed on it; alarms start from that day. */
    private fun withDocumentPickupDate(load: Load): Load {
        if (_uiState.value.mode != AddLoadInputMode.DOCUMENT || load.pickupDate != null) return load
        val now = System.currentTimeMillis()
        val today = java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        return load.copy(pickupDate = LoadPickupDate.fromDocument(_uiState.value.rawText, now, today))
    }

    private fun failSave(saveErrorFormatter: (String) -> String, message: String) {
        _uiState.update { it.copy(isSaving = false, error = saveErrorFormatter(message)) }
    }

    private fun showSaved(persisted: Load) {
        if (_uiState.value.mode == AddLoadInputMode.DOCUMENT) {
            val text = _uiState.value.rawText
            viewModelScope.launch(Dispatchers.IO) {
                val fileName = sourceDocument.attach(persisted.id, text, scanRepository)
                // The rate con file stays with the load (Room 51 `rateConFileName`).
                if (fileName != null && persisted.rateConFileName == null) {
                    loadRepository.getLoadById(persisted.id)?.let { saved ->
                        loadRepository.updateLoad(saved.copy(rateConFileName = fileName))
                    }
                }
            }
        } else {
            sourceDocument.clear()
        }
        pendingTripUpdate = null
        rawWriteJob?.cancel()
        rawDraft.clear()
        val pickup = getFirstPickUpMillis(persisted)
        val offer = pickup?.let { LoadAlarmPlanner.buildOffer(it, System.currentTimeMillis()) }
        val alarmPrompt = if (offer != null && offer.canOffer) {
            LoadAlarmPromptState(
                loadId = persisted.id,
                tripId = persisted.tripId,
                pickupMillis = offer.pickupMillis,
                availablePresets = offer.availablePresets,
            )
        } else {
            null
        }
        _uiState.update {
            it.copy(
                isSaving = false,
                savedLoad = persisted,
                rawText = "",
                manual = ManualLoadFields(date = todayIso()),
                documentName = null,
                alarmPrompt = alarmPrompt,
                previewLoad = null,
                previewHint = null,
                isParsingPreview = false,
                completeness = null,
                review = null,
                confirmIncomplete = null,
                existingTripId = null,
                replaceExistingTrip = false,
                pickupOnlyDate = false,
            )
        }
    }

    private fun scheduleAlarm(triggerAtMillis: Long): LoadAlarmScheduleResult {
        val prompt = _uiState.value.alarmPrompt ?: return LoadAlarmScheduleResult.REJECTED
        val result = LoadAlarmScheduler.schedule(
            context = getApplication(),
            entry = LoadAlarmStore.Entry(
                loadId = prompt.loadId,
                tripId = prompt.tripId,
                triggerAtMillis = triggerAtMillis,
                pickupMillis = prompt.pickupMillis,
            ),
        )
        if (result == LoadAlarmScheduleResult.SCHEDULED) {
            _uiState.update { it.copy(alarmPrompt = null) }
        }
        return result
    }

    private fun todayIso(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun previewHintRes(text: String): Int = when (PasteParseHint.of(text)) {
        PasteParseGap.MISSING_RATE -> com.truckerload.R.string.add_load_preview_missing_rate
        PasteParseGap.MISSING_ADDRESS -> com.truckerload.R.string.add_load_preview_missing_address
        PasteParseGap.MISSING_BOTH -> com.truckerload.R.string.add_load_preview_missing_both
        PasteParseGap.INCOMPLETE -> com.truckerload.R.string.add_load_preview_incomplete
    }

    companion object {
        private const val KEY_DRAFT = "add_load_draft_baseline"
        private const val PREVIEW_DEBOUNCE_MS = 450L
        private const val MIN_PREVIEW_CHARS = 40
    }
}
