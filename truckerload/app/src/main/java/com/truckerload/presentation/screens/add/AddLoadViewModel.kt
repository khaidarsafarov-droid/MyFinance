package com.truckerload.presentation.screens.add
import android.app.Application
import android.database.sqlite.SQLiteException
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.truckerload.data.repository.AiRepository
import com.truckerload.data.repository.LoadRepository
import com.truckerload.domain.model.EquipmentType
import com.truckerload.domain.model.Load
import com.truckerload.domain.model.normalizeTripId
import com.truckerload.domain.parser.FieldConfidence
import com.truckerload.domain.parser.LoadCompleteness
import com.truckerload.domain.parser.LoadDraftFields
import com.truckerload.domain.parser.LoadField
import com.truckerload.domain.parser.LoadReview
import com.truckerload.domain.parser.LoadReviewAnalyzer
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

data class LoadAlarmPromptState(
    val loadId: String,
    val tripId: String,
    val pickupMillis: Long,
    val availablePresets: List<LoadAlarmPlanner.Preset>,
    val showCustomPicker: Boolean = false,
    val customError: String? = null,
)

data class AddLoadUiState(
    val mode: AddLoadInputMode = AddLoadInputMode.MANUAL,
    val rawText: String = "",
    val manual: ManualLoadFields = ManualLoadFields(),
    val documentName: String? = null,
    val isExtractingDocument: Boolean = false,
    val error: String? = null,
    val isSaving: Boolean = false,
    val savedLoad: Load? = null,
    val alarmPrompt: LoadAlarmPromptState? = null,
    val previewLoad: Load? = null,
    val isParsingPreview: Boolean = false,
    val previewHint: String? = null,
    val equipmentType: EquipmentType? = null,
    /** Gaps in the imported draft; drives the review card. */
    val completeness: LoadCompleteness? = null,
    /** Confidence, warnings, broker and windows of the last imported text; null for typed loads. */
    val review: LoadReview? = null,
    /** Set when save is held back until the driver confirms an incomplete load. */
    val confirmIncomplete: LoadCompleteness? = null,
    val showFieldErrors: Boolean = false,
    val fieldErrorNonce: Int = 0,
    val draftBaseline: String? = null,
) {
    fun draftSignature(): String = FormDraft.addLoad(
        mode = mode.name,
        rawText = rawText,
        tripId = manual.tripId,
        date = manual.date,
        rate = manual.rate,
        miles = manual.miles,
        points = manual.allPoints(),
        equipment = equipmentType?.name.orEmpty(),
        documentName = documentName.orEmpty(),
    )

    val isDirty: Boolean get() = FormDraft.isDirty(draftBaseline, draftSignature())
}

@HiltViewModel
class AddLoadViewModel @Inject constructor(
    application: Application,
    private val loadRepository: LoadRepository,
    private val aiRepository: AiRepository,
    private val savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(
        AddLoadUiState(
            rawText = savedStateHandle[KEY_RAW] ?: "",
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
        UserBrokerTemplateStore.publish(getApplication())
        _uiState.update { captureBaseline(it) }
        val initial = _uiState.value.rawText
        if (initial.isNotBlank()) schedulePreview(initial)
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
        savedStateHandle[KEY_RAW] = value
        _uiState.update {
            it.copy(
                rawText = value,
                error = null,
                previewLoad = null,
                previewHint = null,
                isParsingPreview = value.isNotBlank(),
            )
        }
        schedulePreview(value)
    }

    fun setManualTripId(value: String) = updateManual { it.copy(tripId = value) }
    fun setManualDate(value: String) = updateManual { it.copy(date = value) }
    fun setManualRate(value: String) = updateManual { it.copy(rate = value) }
    fun setManualMiles(value: String) = updateManual { it.copy(miles = value) }
    fun setManualPoint(index: Int, value: String) = updateManual { it.withPoint(index, value) }
    fun addManualPoint() = updateManual { it.addPoint() }
    fun removeManualPoint(index: Int) = updateManual { it.removePoint(index) }

    fun importDocument(uri: Uri, mimeType: String?) {
        if (_uiState.value.isExtractingDocument) return
        val name = uri.lastPathSegment?.substringAfterLast('/') ?: mimeType
        val blank = ManualLoadFields(date = todayIso())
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
            result
                .onSuccess { text -> applyDocumentText(text, name) }
                .onFailure {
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
            if (state.isSaving) return@update state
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

    private fun applyDocumentText(text: String, fileName: String? = null) {
        savedStateHandle[KEY_RAW] = text
        previewJob?.cancel()
        val draft = aiRepository.extractLoadFields(text, fileName)
        val fallbackDate = _uiState.value.manual.date.ifBlank { todayIso() }
        val fields = ManualLoadFields.fromDraft(draft, fallbackDate)
        _uiState.update {
            it.copy(
                rawText = text,
                error = null,
                previewLoad = null,
                previewHint = null,
                isParsingPreview = false,
                manual = fields,
                completeness = fields.completeness(),
                review = reviewOf(text, draft),
                confirmIncomplete = null,
            )
        }
    }

    private fun reviewOf(text: String, draft: LoadDraftFields) = LoadReviewAnalyzer.analyze(text, draft)

    private fun updateManual(transform: (ManualLoadFields) -> ManualLoadFields) {
        _uiState.update { state ->
            val manual = transform(state.manual)
            state.copy(
                manual = manual,
                error = null,
                completeness = if (state.completeness == null) null else manual.completeness(),
                review = state.review?.afterEdit(state.manual, manual),
                confirmIncomplete = null,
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
            aiRepository.parseLoadFromUserInput(value)
                .onSuccess { load ->
                    if (generation != previewGeneration || _uiState.value.rawText != value) return@launch
                    _uiState.update {
                        it.copy(previewLoad = load, isParsingPreview = false, previewHint = null)
                    }
                }
                .onFailure {
                    if (generation != previewGeneration || _uiState.value.rawText != value) return@launch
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

    private fun saveManual(
        saveErrorFormatter: (String) -> String,
        onOptimisticInsert: ((Load) -> Unit)?,
        skipConfirmation: Boolean = false,
    ) {
        val fields = _uiState.value.manual
        val rate = fields.parsedRate() ?: 0.0
        if (rate <= 0.0) {
            _uiState.update {
                it.copy(
                    isSaving = false,
                    error = getApplication<Application>().getString(com.truckerload.R.string.field_error_amount_example),
                    showFieldErrors = true,
                    fieldErrorNonce = it.fieldErrorNonce + 1,
                )
            }
            return
        }
        if (fields.filledPoints().isEmpty()) {
            _uiState.update {
                it.copy(
                    isSaving = false,
                    error = getApplication<Application>().getString(com.truckerload.R.string.add_load_manual_address_required),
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
            ),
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
                aiRepository.parseLoadFromUserInput(text)
            }
            parseResult
                .onSuccess { persistLoad(it, saveErrorFormatter, onOptimisticInsert) }
                .onFailure { fallBackToReview(text, parseFailedFallback) }
        }
    }

    /**
     * Pasted text that does not parse into a full load is not an error: keep whatever
     * fields were recognized and let the driver complete and confirm them.
     */
    private fun fallBackToReview(text: String, parseFailedFallback: String) {
        val draft = aiRepository.extractLoadFields(text)
        if (draft.isEmpty()) {
            _uiState.update { it.copy(isSaving = false, error = parseFailedFallback) }
            return
        }
        val fields = ManualLoadFields.fromDraft(draft, _uiState.value.manual.date.ifBlank { todayIso() })
        _uiState.update {
            it.copy(
                isSaving = false,
                mode = AddLoadInputMode.MANUAL,
                manual = fields,
                completeness = fields.completeness(),
                review = reviewOf(text, draft),
                confirmIncomplete = null,
                error = getApplication<Application>().getString(
                    com.truckerload.R.string.add_load_review_needed,
                ),
            )
        }
    }

    @Suppress("LongMethod")
    private fun persistLoad(load: Load, saveErrorFormatter: (String) -> String, onOptimisticInsert: ((Load) -> Unit)?) {
        viewModelScope.launch {
            try {
                val typed = LoadDateRepair.ensureDate(load).withReportingWeek()
                // FIX: same Trip ID must update (unique tripId) instead of crashing / orphaning stops
                val tripId = typed.tripId.trim()
                val existing = if (tripId.isNotBlank()) {
                    loadRepository.getByTripId(tripId)
                        ?: loadRepository.getByTripId(normalizeTripId(tripId))
                } else {
                    null
                }
                val persisted = if (existing != null) {
                    val updated = typed.copy(id = existing.id, parsedAt = existing.parsedAt)
                    loadRepository.updateLoad(updated)
                    updated
                } else {
                    loadRepository.insertLoad(typed, reviveDeleted = true)
                    typed
                }
                // FIX: alarm / journal must use the Room row id after an update
                onOptimisticInsert?.invoke(persisted)
                savedStateHandle[KEY_RAW] = ""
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
                    )
                }
            } catch (e: SQLiteException) {
                _uiState.update {
                    it.copy(isSaving = false, error = saveErrorFormatter(e.message.orEmpty()))
                }
            } catch (e: IOException) {
                _uiState.update {
                    it.copy(isSaving = false, error = saveErrorFormatter(e.message.orEmpty()))
                }
            } catch (e: IllegalArgumentException) {
                _uiState.update {
                    it.copy(isSaving = false, error = saveErrorFormatter(e.message.orEmpty()))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalStateException) {
                _uiState.update {
                    it.copy(isSaving = false, error = saveErrorFormatter(e.message.orEmpty()))
                }
            }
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
        private const val KEY_RAW = "add_load_raw_text"
        private const val KEY_DRAFT = "add_load_draft_baseline"
        private const val PREVIEW_DEBOUNCE_MS = 450L
        private const val MIN_PREVIEW_CHARS = 40
    }
}

/** A field the driver edited by hand is no longer "please check". */
internal fun LoadReview.afterEdit(before: ManualLoadFields, after: ManualLoadFields): LoadReview {
    val edited = buildSet {
        if (before.rate != after.rate) add(LoadField.RATE)
        if (before.miles != after.miles) add(LoadField.MILES)
        if (before.pointA != after.pointA) add(LoadField.PICKUP)
        if (before.pointB != after.pointB) add(LoadField.DELIVERY)
        if (before.tripId != after.tripId) add(LoadField.TRIP_ID)
        if (before.date != after.date) add(LoadField.DATE)
    }
    if (edited.isEmpty()) return this
    return copy(confidence = confidence + edited.associateWith { FieldConfidence.HIGH })
}
