package com.truckerload.presentation.screens.paycheck

import android.content.Context
import android.net.Uri
import com.truckerload.R
import com.truckerload.data.repository.PaycheckRepository
import com.truckerload.domain.model.Paycheck
import com.truckerload.domain.money.Money
import com.truckerload.domain.paycheck.PaycheckDetailFields
import com.truckerload.domain.paycheck.PaycheckSalaryFields
import com.truckerload.presentation.utils.launchExclusive
import com.truckerload.utils.PaycheckSourceFiles
import com.truckerload.utils.applyUtcDatePickerDay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The edit sheet: every field the add form has (same as iOS). Week stays; the pay date can change. */
data class PaycheckEditorState(
    val paycheck: Paycheck,
    val netText: String,
    val details: PaycheckDetailFields,
    val depositDate: Long,
    val sourceFileName: String?,
    val sourceFilePath: String?,
    val originalSourceFilePath: String?,
    val error: PaycheckSalaryFields.Error? = null,
    val detailError: PaycheckDetailFields.Field? = null,
    val attachFailed: Boolean = false,
    val actionErrorRes: Int? = null,
    val fileAvailable: Boolean = false,
) {
    /** "Not saved on this phone" only when a file was attached and its copy is gone. */
    val showFileMissing: Boolean get() = !sourceFileName.isNullOrBlank() && !fileAvailable
}

/** What the edit sheet can ask for; [PaycheckEditorController] is the real one. */
interface PaycheckEditorActions {
    fun dismiss()
    fun update(transform: (PaycheckEditorState) -> PaycheckEditorState)
    fun updateDetails(transform: (PaycheckDetailFields) -> PaycheckDetailFields)
    fun setDepositDay(utcMidnightMillis: Long)
    fun save()
}

/**
 * Edit-sheet state and writes, kept out of [PaycheckJournalViewModel] so each stays small.
 * Saving never touches [Paycheck.addedAt] semantics beyond the repository's sync bump.
 */
class PaycheckEditorController(
    private val scope: CoroutineScope,
    private val repository: PaycheckRepository,
    private val appContext: Context,
    private val isSaving: MutableStateFlow<Boolean>,
) : PaycheckEditorActions {
    private val _state = MutableStateFlow<PaycheckEditorState?>(null)
    val state: StateFlow<PaycheckEditorState?> = _state.asStateFlow()

    fun open(paycheck: Paycheck) {
        scope.launch {
            val available = withContext(Dispatchers.IO) {
                PaycheckSourceFiles.exists(appContext, paycheck.sourceFilePath)
            }
            _state.value = PaycheckEditorState(
                paycheck = paycheck,
                netText = PaycheckSalaryFields.formatAmount(paycheck.netAmount),
                details = PaycheckDetailFields.from(paycheck),
                depositDate = paycheck.payDateMillis,
                sourceFileName = paycheck.sourceFileName,
                sourceFilePath = paycheck.sourceFilePath,
                originalSourceFilePath = paycheck.sourceFilePath,
                fileAvailable = available,
            )
        }
    }

    override fun dismiss() {
        if (isSaving.value) return
        val extraPath = _state.value?.let { current ->
            current.sourceFilePath?.takeIf { it != current.originalSourceFilePath }
        }
        _state.value = null
        if (extraPath != null) {
            scope.launch(Dispatchers.IO) { PaycheckSourceFiles.delete(appContext, extraPath) }
        }
    }

    override fun update(transform: (PaycheckEditorState) -> PaycheckEditorState) {
        val current = _state.value ?: return
        val next = transform(current)
        val stillInvalid = current.error != null && PaycheckSalaryFields.validate(next.netText) != null
        _state.value = next.copy(
            error = if (stillInvalid) PaycheckSalaryFields.Error.NET else null,
            detailError = null,
            attachFailed = false,
        )
    }

    override fun updateDetails(transform: (PaycheckDetailFields) -> PaycheckDetailFields) =
        update { it.copy(details = transform(it.details)) }

    /** Date picker millis are UTC midnight; the time of day of the old pay date is kept. */
    override fun setDepositDay(utcMidnightMillis: Long) =
        update { it.copy(depositDate = applyUtcDatePickerDay(utcMidnightMillis, it.depositDate)) }

    fun attachOriginal(uri: Uri) {
        if (_state.value == null || isSaving.value) return
        PaycheckSourceFiles.takePersistableRead(appContext, uri)
        scope.launch {
            val displayName = withContext(Dispatchers.IO) { PaycheckSourceFiles.displayName(appContext, uri) }
            val copied = withContext(Dispatchers.IO) {
                PaycheckSourceFiles.copyFromUri(appContext, uri, displayName)
            }
            val latest = _state.value ?: return@launch
            if (copied == null) {
                _state.value = latest.copy(attachFailed = true)
                return@launch
            }
            withContext(Dispatchers.IO) {
                latest.sourceFilePath
                    ?.takeIf { it != latest.originalSourceFilePath && it != copied }
                    ?.let { PaycheckSourceFiles.delete(appContext, it) }
            }
            _state.value = latest.copy(
                sourceFilePath = copied,
                sourceFileName = displayName.ifBlank { latest.sourceFileName },
                attachFailed = false,
                fileAvailable = true,
            )
        }
    }

    override fun save() = save {}

    fun save(onSaved: (Paycheck) -> Unit) {
        val current = _state.value ?: return
        val error = PaycheckSalaryFields.validate(current.netText)
        if (error != null) {
            _state.value = current.copy(error = error)
            return
        }
        current.details.invalidField()?.let { field ->
            _state.value = current.copy(detailError = field)
            return
        }
        val net = PaycheckSalaryFields.parseAmount(current.netText) ?: return
        scope.launchExclusive(
            isSaving,
            TAG,
            onError = { _state.value = current.copy(actionErrorRes = R.string.paycheck_save_failed) },
        ) {
            val updated = applyEdit(current, Money.fromDollars(net))
            repository.updatePaycheck(updated)
            val previousPath = current.originalSourceFilePath
            if (previousPath != null && previousPath != current.sourceFilePath) {
                withContext(Dispatchers.IO) { PaycheckSourceFiles.delete(appContext, previousPath) }
            }
            _state.value = null
            onSaved(updated)
        }
    }

    companion object {
        private const val TAG = "PaycheckEditor"

        /** The edited row: the week and the sync timestamp stay; everything the sheet shows is written. */
        internal fun applyEdit(state: PaycheckEditorState, net: Money): Paycheck = state.paycheck.copy(
            netAmount = net,
            grossAmount = state.details.grossMoney(),
            deductions = state.details.deductionsMoney(),
            miles = state.details.milesValue(),
            company = state.details.companyValue(),
            notes = state.details.notesValue(),
            depositDate = state.depositDate,
            sourceFileName = state.sourceFileName,
            sourceFilePath = state.sourceFilePath,
        )
    }
}
