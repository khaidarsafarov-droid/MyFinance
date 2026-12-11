package com.truckerload.presentation.screens.add

import android.app.Application
import android.database.sqlite.SQLiteException
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.truckerload.R
import com.truckerload.data.preferences.LastUsedDefaultsStore
import com.truckerload.data.repository.PaycheckRepository
import com.truckerload.domain.model.Paycheck
import com.truckerload.domain.money.Money
import com.truckerload.domain.parser.PaycheckTextParser
import com.truckerload.domain.paycheck.PaycheckDetailFields
import com.truckerload.utils.AmountInputValidator
import com.truckerload.utils.LoadDocumentTextExtractor
import com.truckerload.utils.PaycheckSourceFiles
import com.truckerload.utils.applyUtcDatePickerDay
import com.truckerload.utils.dateStringToStartOfDayMillis
import com.truckerload.utils.getCurrentWeekNumberAndYear
import com.truckerload.utils.getMillisForWeek
import com.truckerload.utils.getWeekNumberAndYearFromDate
import com.truckerload.utils.getWeekRange
import com.truckerload.utils.shiftWeekNumberAndYear
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.Calendar
import java.util.Locale
import javax.inject.Inject

data class AddPaycheckUiState(
    val amountText: String = "",
    val recordedAtMillis: Long = System.currentTimeMillis(),
    val weekNumber: Int = 1,
    val year: Int = 1970,
    val isSaving: Boolean = false,
    val isParsingFile: Boolean = false,
    val error: String? = null,
    val saved: Boolean = false,
    val showSaveDialog: Boolean = false,
    val lastAmount: Double? = null,
    val sourceFileName: String? = null,
    val sourceFilePath: String? = null,
    val rawExtractedText: String = "",
    val driverName: String? = null,
    val grossAmount: Double? = null,
    val parseNotice: String? = null,
    val showFieldErrors: Boolean = false,
    val fieldErrorNonce: Int = 0,
    val draftBaseline: String? = null,
    /** Week already has a paycheck: waiting for "Add anyway / Replace / Cancel". */
    val pendingDuplicate: PaycheckDuplicatePrompt? = null,
    /** Gross, deductions, miles, company, notes (typed or from the statement). */
    val details: PaycheckDetailFields = PaycheckDetailFields(),
    /** Statement date `yyyy-MM-dd` read from the file. */
    val settlementDate: String? = null,
    val detailError: PaycheckDetailFields.Field? = null,
) {
    fun draftSignature(): String = FormDraft.paycheck(
        amount = amountText,
        recordedAtMillis = recordedAtMillis,
        weekNumber = weekNumber,
        year = year,
        sourceFileName = sourceFileName.orEmpty(),
        rawText = rawExtractedText,
    ) + details.signature()

    val isDirty: Boolean get() = FormDraft.isDirty(draftBaseline, draftSignature())
}

/** What the duplicate dialog shows: the week, the latest existing net, the new net and how many exist. */
data class PaycheckDuplicatePrompt(
    val weekLabel: String,
    val existingNet: Money,
    val newNet: Double,
    val existingCount: Int,
)

/** How a save treats a week that already has a paycheck. */
internal enum class PaycheckSaveMode { ASK, ADD_ANYWAY, REPLACE }

/**
 * The week the driver picked with the arrows, plus the deposit clock from the save dialog.
 * Changing that clock must not move the paycheck into another reporting week.
 */
internal data class PaycheckDepositEdit(
    val weekNumber: Int,
    val year: Int,
    val recordedAtMillis: Long,
)

internal fun PaycheckDepositEdit.withRecordedAt(millis: Long): PaycheckDepositEdit =
    copy(recordedAtMillis = millis)

@HiltViewModel
class AddPaycheckViewModel @Inject constructor(
    application: Application,
    private val paycheckRepository: PaycheckRepository,
    private val lastUsedDefaultsStore: LastUsedDefaultsStore,
    private val savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {

    private val initialWeekAndYear = getCurrentWeekNumberAndYear()

    private val _uiState = MutableStateFlow(
        AddPaycheckUiState(
            details = PaycheckDetailFields(
                gross = savedStateHandle[KEY_GROSS] ?: "",
                deductions = savedStateHandle[KEY_DEDUCTIONS] ?: "",
                miles = savedStateHandle[KEY_MILES] ?: "",
                company = savedStateHandle[KEY_COMPANY] ?: "",
                notes = savedStateHandle[KEY_NOTES] ?: "",
            ),
            amountText = savedStateHandle[KEY_AMOUNT_TEXT] ?: "",
            recordedAtMillis = savedStateHandle[KEY_RECORDED_AT_MILLIS] ?: System.currentTimeMillis(),
            weekNumber = savedStateHandle[KEY_WEEK_NUMBER] ?: initialWeekAndYear.first,
            year = savedStateHandle[KEY_YEAR] ?: initialWeekAndYear.second,
            showSaveDialog = savedStateHandle[KEY_SHOW_SAVE_DIALOG] ?: false,
            lastAmount = lastUsedDefaultsStore.lastPaycheckAmount.value,
        ),
    )
    val uiState: StateFlow<AddPaycheckUiState> = _uiState.asStateFlow()

    private var pendingSourceUri: Uri? = null
    private var unsavedTemp: File? = null

    @Volatile
    private var cleared = false

    init {
        val baseline = savedStateHandle.get<String>(KEY_DRAFT) ?: _uiState.value.draftSignature().also {
            savedStateHandle[KEY_DRAFT] = it
        }
        _uiState.update { it.copy(draftBaseline = baseline) }
    }

    fun setAmountText(value: String) {
        savedStateHandle[KEY_AMOUNT_TEXT] = value
        _uiState.update { it.copy(amountText = value, error = null) }
    }

    fun updateDetails(transform: (PaycheckDetailFields) -> PaycheckDetailFields) {
        val next = transform(_uiState.value.details)
        saveDetails(next)
        _uiState.update { it.copy(details = next, detailError = null, error = null) }
    }

    private fun saveDetails(details: PaycheckDetailFields) {
        savedStateHandle[KEY_GROSS] = details.gross
        savedStateHandle[KEY_DEDUCTIONS] = details.deductions
        savedStateHandle[KEY_MILES] = details.miles
        savedStateHandle[KEY_COMPANY] = details.company
        savedStateHandle[KEY_NOTES] = details.notes
    }

    fun applyLastAmount() {
        val last = _uiState.value.lastAmount ?: return
        val text = if (last % 1.0 == 0.0) {
            last.toLong().toString()
        } else {
            String.format(Locale.US, "%.2f", last)
        }
        setAmountText(text)
    }

    fun importFile(uri: Uri, mimeType: String?) {
        if (_uiState.value.isParsingFile || _uiState.value.isSaving) return
        val extractor = LoadDocumentTextExtractor(getApplication())
        val displayName = extractor.displayName(uri).ifBlank {
            uri.lastPathSegment?.substringAfterLast('/').orEmpty()
        }
        pendingSourceUri = uri
        PaycheckSourceFiles.takePersistableRead(getApplication(), uri)
        _uiState.update {
            it.copy(
                isParsingFile = true,
                error = null,
                parseNotice = null,
                sourceFileName = displayName.ifBlank { null },
                sourceFilePath = null,
            )
        }
        viewModelScope.launch {
            val staged = withContext(Dispatchers.IO) {
                deleteUnsavedTemp()
                PaycheckSourceFiles.stageImport(getApplication(), uri, displayName)
            }
            when (staged) {
                PaycheckSourceFiles.StagedImport.TooLarge ->
                    failImport(R.string.p0_06_paycheck_file_too_large)

                PaycheckSourceFiles.StagedImport.Failed ->
                    failImport(R.string.add_paycheck_file_read_failed)

                is PaycheckSourceFiles.StagedImport.Ready ->
                    readStaged(extractor, staged.file, displayName, mimeType)
            }
        }
    }

    private suspend fun readStaged(extractor: LoadDocumentTextExtractor, file: File, name: String, mime: String?) {
        holdTemp(file)
        val textResult = withContext(Dispatchers.IO) {
            extractor.extract(Uri.fromFile(file), mime)
        }
        textResult.fold(
            onSuccess = { text -> applyParsedFile(text, name, null) },
            onFailure = {
                _uiState.update {
                    it.copy(
                        isParsingFile = false,
                        sourceFilePath = null,
                        error = getApplication<Application>().getString(R.string.add_paycheck_file_read_failed),
                        parseNotice = null,
                    )
                }
            },
        )
    }

    private fun failImport(messageRes: Int) {
        pendingSourceUri = null
        deleteUnsavedTemp()
        _uiState.update {
            it.copy(
                isParsingFile = false,
                sourceFileName = null,
                sourceFilePath = null,
                error = getApplication<Application>().getString(messageRes),
                parseNotice = null,
            )
        }
    }

    fun openImportedFile(context: android.content.Context): Boolean {
        val state = _uiState.value
        if (PaycheckSourceFiles.open(context, state.sourceFilePath, state.sourceFileName)) {
            return true
        }
        val uri = pendingSourceUri ?: return false
        return PaycheckSourceFiles.openUri(context, uri, state.sourceFileName)
    }

    private fun applyParsedFile(text: String, fileName: String, sourceFilePath: String?) {
        val parsed = PaycheckTextParser.parse(text, fileName)
        if (parsed == null) {
            _uiState.update {
                it.copy(
                    isParsingFile = false,
                    rawExtractedText = text,
                    sourceFileName = fileName.ifBlank { null },
                    sourceFilePath = sourceFilePath,
                    error = getApplication<Application>().getString(R.string.add_paycheck_file_parse_failed),
                    parseNotice = null,
                )
            }
            return
        }
        val amountText = formatAmountText(parsed.netAmount)
        savedStateHandle[KEY_AMOUNT_TEXT] = amountText
        val weekStart = parsed.weekStartDate
        if (!weekStart.isNullOrBlank()) {
            val (week, year) = getWeekNumberAndYearFromDate(weekStart)
            setWeekAndYear(week, year)
        }
        parsed.settlementDate?.let(::dateStringToStartOfDayMillis)?.let { start ->
            setRecordedAtMillis(start + NOON_OFFSET_MILLIS)
        }
        val details = PaycheckDetailFields.fromParse(parsed, _uiState.value.details)
        saveDetails(details)
        _uiState.update {
            it.copy(
                amountText = amountText,
                isParsingFile = false,
                error = null,
                rawExtractedText = text,
                sourceFileName = fileName.ifBlank { null },
                sourceFilePath = sourceFilePath,
                driverName = parsed.driverName,
                grossAmount = parsed.grossAmount,
                details = details,
                settlementDate = parsed.settlementDate,
                detailError = null,
                parseNotice = if (parsed.confidence == "low") {
                    getApplication<Application>().getString(R.string.add_paycheck_file_totals_mismatch)
                } else {
                    getApplication<Application>().getString(R.string.add_paycheck_file_parsed)
                },
            )
        }
    }

    fun selectPreviousWeek() {
        val state = _uiState.value
        val (week, year) = shiftWeekNumberAndYear(state.weekNumber, state.year, -1)
        setWeekAndYear(week, year)
    }

    fun selectNextWeek() {
        val state = _uiState.value
        val (week, year) = shiftWeekNumberAndYear(state.weekNumber, state.year, 1)
        setWeekAndYear(week, year)
    }

    fun openSaveDialog() {
        if (_uiState.value.isSaving) return
        if (AmountInputValidator.parsePositiveAmount(_uiState.value.amountText) == null) {
            _uiState.update {
                it.copy(
                    error = getApplication<Application>().getString(R.string.field_error_amount_example),
                    showFieldErrors = true,
                    fieldErrorNonce = it.fieldErrorNonce + 1,
                )
            }
            return
        }
        _uiState.value.details.invalidField()?.let { field ->
            _uiState.update {
                it.copy(
                    detailError = field,
                    showFieldErrors = true,
                    fieldErrorNonce = it.fieldErrorNonce + 1,
                )
            }
            return
        }
        savedStateHandle[KEY_SHOW_SAVE_DIALOG] = true
        _uiState.update {
            it.copy(
                error = null,
                showSaveDialog = true,
            )
        }
    }

    fun dismissSaveDialog() {
        savedStateHandle[KEY_SHOW_SAVE_DIALOG] = false
        _uiState.update { it.copy(showSaveDialog = false) }
    }

    fun setRecordedDate(selectedDateMillis: Long) {
        // FIX: DatePicker millis are UTC midnight — local Calendar shifted US timezones back a day
        setRecordedAtMillis(applyUtcDatePickerDay(selectedDateMillis, _uiState.value.recordedAtMillis))
    }

    fun setRecordedTime(hour: Int, minute: Int) {
        val current = Calendar.getInstance().apply {
            timeInMillis = _uiState.value.recordedAtMillis
        }
        current.set(Calendar.HOUR_OF_DAY, hour)
        current.set(Calendar.MINUTE, minute)
        setRecordedAtMillis(current.timeInMillis)
    }

    fun save() = save(PaycheckSaveMode.ASK)

    /** "Add anyway": keep the week's paycheck and save this one next to it. */
    fun confirmAddAnyway() {
        if (_uiState.value.pendingDuplicate == null) return
        _uiState.update { it.copy(pendingDuplicate = null) }
        save(PaycheckSaveMode.ADD_ANYWAY)
    }

    /** "Replace": overwrite the week's latest paycheck with exactly what this form holds. */
    fun confirmReplace() {
        if (_uiState.value.pendingDuplicate == null) return
        _uiState.update { it.copy(pendingDuplicate = null) }
        save(PaycheckSaveMode.REPLACE)
    }

    /** "Cancel": nothing is written; the form keeps what was typed, including the file. */
    fun cancelReplace() {
        _uiState.update { it.copy(pendingDuplicate = null) }
    }

    override fun onCleared() {
        cleared = true
        pendingSourceUri = null
        deleteUnsavedTemp()
    }

    private fun save(mode: PaycheckSaveMode) {
        val state = _uiState.value
        val amount = AmountInputValidator.parsePositiveAmount(state.amountText)
        if (amount == null || state.isSaving) {
            if (amount == null) {
                _uiState.update {
                    it.copy(error = getApplication<Application>().getString(R.string.common_amount_must_be_positive))
                }
            }
            return
        }
        _uiState.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            try {
                persistPaycheck(state, amount, mode)
            } catch (e: CancellationException) {
                throw e
            } catch (e: SQLiteException) {
                failSave(e)
            } catch (e: IOException) {
                failSave(e)
            } catch (e: IllegalArgumentException) {
                failSave(e)
            } catch (e: IllegalStateException) {
                failSave(e)
            }
        }
    }

    private fun failSave(e: Exception) {
        _uiState.update {
            it.copy(
                isSaving = false,
                error = e.message ?: getApplication<Application>().getString(R.string.common_save_failed),
            )
        }
    }

    private suspend fun persistPaycheck(state: AddPaycheckUiState, amount: Double, mode: PaycheckSaveMode) {
        val weekNumber = state.weekNumber
        val year = state.year
        val (weekStart, weekEnd, weekLabel) = getWeekRange(weekNumber, year)
        val pendingUri = pendingSourceUri
        // Check the week BEFORE copying any file, so "Cancel" leaves no orphan copies (audit G3-13).
        val sameWeek = withContext(Dispatchers.IO) {
            paycheckRepository.getPaychecksForWeekOnce(weekNumber, year)
        }
        val latest = sameWeek.firstOrNull()
        if (latest != null && mode == PaycheckSaveMode.ASK) {
            savedStateHandle[KEY_SHOW_SAVE_DIALOG] = false
            _uiState.update {
                it.copy(
                    isSaving = false,
                    showSaveDialog = false,
                    pendingDuplicate = PaycheckDuplicatePrompt(weekLabel, latest.netAmount, amount, sameWeek.size),
                )
            }
            return
        }
        val copiedPath = withContext(Dispatchers.IO) {
            val temp = unsavedTemp
            if (temp != null && temp.exists()) {
                PaycheckSourceFiles.promoteStaged(getApplication(), temp, state.sourceFileName)
            } else {
                null
            }
        }
        if (state.sourceFileName != null && copiedPath == null && pendingUri != null) {
            _uiState.update {
                it.copy(
                    isSaving = false,
                    error = getApplication<Application>().getString(R.string.paycheck_attach_failed),
                )
            }
            return
        }
        val replaced = latest?.takeIf { mode == PaycheckSaveMode.REPLACE }
        val paycheck = PaycheckFormBuilder.build(
            form = state,
            amount = amount,
            replacedId = replaced?.id,
            copiedPath = copiedPath,
            week = Triple(weekStart, weekEnd, weekLabel),
        )
        withContext(Dispatchers.IO) {
            if (replaced != null) {
                paycheckRepository.updatePaycheck(paycheck.copy(addedAt = replaced.addedAt))
                // Replace means the new form wins whole: the old original goes unless it is reused.
                val oldPath = replaced.sourceFilePath
                if (!oldPath.isNullOrBlank() && oldPath != copiedPath) {
                    PaycheckSourceFiles.delete(getApplication(), oldPath)
                }
            } else {
                paycheckRepository.insertPaycheck(paycheck)
            }
        }
        onSaved(amount, weekNumber, year)
    }

    private fun holdTemp(file: File) {
        val previous = unsavedTemp
        unsavedTemp = if (cleared) null else file
        if (previous != null && previous != file) previous.delete()
        if (cleared) file.delete()
    }

    private fun deleteUnsavedTemp() {
        val file = unsavedTemp
        unsavedTemp = null
        file?.delete()
    }

    private fun onSaved(amount: Double, weekNumber: Int, year: Int) {
        pendingSourceUri = null
        deleteUnsavedTemp()
        lastUsedDefaultsStore.savePaycheckAmount(amount)
        savedStateHandle[KEY_AMOUNT_TEXT] = ""
        savedStateHandle[KEY_WEEK_NUMBER] = weekNumber
        savedStateHandle[KEY_YEAR] = year
        savedStateHandle[KEY_SHOW_SAVE_DIALOG] = false
        _uiState.update {
            it.copy(
                amountText = "",
                weekNumber = weekNumber,
                year = year,
                isSaving = false,
                saved = true,
                showSaveDialog = false,
                lastAmount = amount,
                sourceFileName = null,
                sourceFilePath = null,
                rawExtractedText = "",
                driverName = null,
                grossAmount = null,
                parseNotice = null,
                details = PaycheckDetailFields(),
                settlementDate = null,
                detailError = null,
            )
        }
        saveDetails(PaycheckDetailFields())
    }

    fun clearSaved() {
        _uiState.update { it.copy(saved = false) }
    }

    private fun setWeekAndYear(weekNumber: Int, year: Int) {
        val millis = getMillisForWeek(weekNumber, year)
        savedStateHandle[KEY_WEEK_NUMBER] = weekNumber
        savedStateHandle[KEY_YEAR] = year
        savedStateHandle[KEY_RECORDED_AT_MILLIS] = millis
        _uiState.update {
            it.copy(
                weekNumber = weekNumber,
                year = year,
                recordedAtMillis = millis,
                error = null,
            )
        }
    }

    private fun setRecordedAtMillis(value: Long) {
        val kept = PaycheckDepositEdit(
            weekNumber = _uiState.value.weekNumber,
            year = _uiState.value.year,
            recordedAtMillis = _uiState.value.recordedAtMillis,
        ).withRecordedAt(value)
        savedStateHandle[KEY_RECORDED_AT_MILLIS] = kept.recordedAtMillis
        _uiState.update { it.copy(recordedAtMillis = kept.recordedAtMillis, error = null) }
    }

    companion object {
        internal fun formatAmountText(amount: Double): String = if (amount % 1.0 == 0.0) {
            amount.toLong().toString()
        } else {
            String.format(Locale.US, "%.2f", amount)
        }

        private const val KEY_AMOUNT_TEXT = "add_paycheck_amount_text"
        private const val KEY_RECORDED_AT_MILLIS = "add_paycheck_recorded_at_millis"
        private const val KEY_WEEK_NUMBER = "add_paycheck_week_number"
        private const val KEY_YEAR = "add_paycheck_year"
        private const val KEY_SHOW_SAVE_DIALOG = "add_paycheck_show_save_dialog"
        private const val KEY_DRAFT = "add_paycheck_draft_baseline"
        private const val KEY_GROSS = "add_paycheck_gross"
        private const val KEY_DEDUCTIONS = "add_paycheck_deductions"
        private const val KEY_MILES = "add_paycheck_miles"
        private const val KEY_COMPANY = "add_paycheck_company"
        private const val KEY_NOTES = "add_paycheck_notes"
        private const val NOON_OFFSET_MILLIS = 12L * 60 * 60 * 1000

        /**
         * Opens the form on [weekNumber]/[year] (the missing-week banner's "Add").
         * Call on the new back-stack entry's handle right after navigating.
         */
        fun prefillWeek(handle: SavedStateHandle, weekNumber: Int, year: Int) {
            if (handle.contains(KEY_WEEK_NUMBER)) return
            handle[KEY_WEEK_NUMBER] = weekNumber
            handle[KEY_YEAR] = year
            handle[KEY_RECORDED_AT_MILLIS] = getMillisForWeek(weekNumber, year)
        }
    }
}
