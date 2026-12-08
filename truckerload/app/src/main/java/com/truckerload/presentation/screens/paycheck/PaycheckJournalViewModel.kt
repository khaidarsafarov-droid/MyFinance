package com.truckerload.presentation.screens.paycheck

import com.truckerload.R

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.truckerload.data.repository.PaycheckRepository
import com.truckerload.domain.model.Paycheck
import com.truckerload.domain.model.PaycheckJournalFilter
import com.truckerload.domain.money.Money
import com.truckerload.domain.money.sum
import com.truckerload.presentation.ScreenPhase
import com.truckerload.presentation.reloadList
import com.truckerload.presentation.toPhase
import com.truckerload.domain.paycheck.PaycheckSalaryFields
import com.truckerload.presentation.utils.launchExclusive
import com.truckerload.utils.PaycheckSourceFiles
import com.truckerload.utils.getCurrentWeekNumberAndYear
import com.truckerload.utils.getWeekRange
import com.truckerload.utils.shiftWeekNumberAndYear
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class PaycheckEditorState(
    val paycheck: Paycheck,
    val netText: String,
    val sourceFileName: String?,
    val sourceFilePath: String?,
    val originalSourceFilePath: String?,
    val error: PaycheckSalaryFields.Error? = null,
    val attachFailed: Boolean = false,
    val actionErrorRes: Int? = null,
    val fileAvailable: Boolean = false,
)

data class PaycheckJournalUiState(
    val weekNumber: Int,
    val year: Int,
    val weekLabel: String,
    val showAllWeeks: Boolean,
    val searchQuery: String,
    val entries: List<Paycheck>,
    val total: Double,
    val editor: PaycheckEditorState? = null,
    val isSaving: Boolean = false,
    val phase: ScreenPhase = ScreenPhase.Loading,
)

@HiltViewModel
class PaycheckJournalViewModel @Inject constructor(
    private val paycheckRepository: PaycheckRepository,
    @param:ApplicationContext private val appContext: Context,
) : ViewModel() {

    private val initialWeek = getCurrentWeekNumberAndYear()
    private val weekNumber = MutableStateFlow(initialWeek.first)
    private val year = MutableStateFlow(initialWeek.second)
    private val allWeeks = MutableStateFlow(true)
    private val searchQuery = MutableStateFlow("")
    private val editor = MutableStateFlow<PaycheckEditorState?>(null)
    private val isSaving = MutableStateFlow(false)
    private val reload = MutableStateFlow(0)
    private val paychecks = reload.reloadList { paycheckRepository.getAllPaychecks() }

    private val journal = combine(
        paychecks,
        weekNumber,
        year,
        allWeeks,
        searchQuery,
    ) { result, week, yr, showAll, query ->
        val all = result.getOrDefault(emptyList())
        val scoped = if (showAll) {
            PaycheckJournalFilter.all(all)
        } else {
            PaycheckJournalFilter.forWeek(all, week, yr)
        }
        val visible = PaycheckJournalFilter.matching(scoped, query)
        val (_, _, weekLabel) = getWeekRange(week, yr)
        JournalSlice(
            weekNumber = week,
            year = yr,
            weekLabel = weekLabel,
            showAllWeeks = showAll,
            searchQuery = query,
            entries = if (result.isSuccess) visible else emptyList(),
            total = if (result.isSuccess) visible.map { it.netAmount }.sum().cents / 100.0 else 0.0,
            phase = result.toPhase(visible.isEmpty()),
        )
    }

    val uiState: StateFlow<PaycheckJournalUiState> = combine(
        journal,
        editor,
        isSaving,
    ) { slice, openEditor, saving ->
        PaycheckJournalUiState(
            weekNumber = slice.weekNumber,
            year = slice.year,
            weekLabel = slice.weekLabel,
            showAllWeeks = slice.showAllWeeks,
            searchQuery = slice.searchQuery,
            entries = slice.entries,
            total = slice.total,
            editor = openEditor,
            isSaving = saving,
            phase = slice.phase,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PaycheckJournalUiState(
            weekNumber = initialWeek.first,
            year = initialWeek.second,
            weekLabel = getWeekRange(initialWeek.first, initialWeek.second).third,
            showAllWeeks = true,
            searchQuery = "",
            entries = emptyList(),
            total = 0.0,
        ),
    )

    fun retry() {
        reload.value += 1
    }

    fun selectPreviousWeek() = shiftWeek(-1)

    fun selectNextWeek() = shiftWeek(1)

    fun showAllWeeks() {
        allWeeks.value = true
    }

    fun showThisWeek() {
        allWeeks.value = false
    }

    fun setSearchQuery(value: String) {
        searchQuery.value = value
    }

    fun openEditor(paycheck: Paycheck) {
        viewModelScope.launch {
            val available = withContext(Dispatchers.IO) {
                PaycheckSourceFiles.exists(appContext, paycheck.sourceFilePath)
            }
            editor.value = PaycheckEditorState(
                paycheck = paycheck,
                netText = PaycheckSalaryFields.formatAmount(paycheck.netAmount),
                sourceFileName = paycheck.sourceFileName,
                sourceFilePath = paycheck.sourceFilePath,
                originalSourceFilePath = paycheck.sourceFilePath,
                fileAvailable = available,
            )
        }
    }

    fun dismissEditor() {
        if (isSaving.value) return
        val extraPath = editor.value?.let { current ->
            current.sourceFilePath?.takeIf { it != current.originalSourceFilePath }
        }
        editor.value = null
        if (extraPath != null) {
            viewModelScope.launch(Dispatchers.IO) {
                PaycheckSourceFiles.delete(appContext, extraPath)
            }
        }
    }

    fun updateEditor(transform: (PaycheckEditorState) -> PaycheckEditorState) {
        val current = editor.value ?: return
        val next = transform(current)
        val stillInvalid = current.error != null &&
            PaycheckSalaryFields.validate(next.netText) != null
        editor.value = next.copy(
            error = if (stillInvalid) PaycheckSalaryFields.Error.NET else null,
            attachFailed = false,
        )
    }

    fun attachOriginal(uri: Uri) {
        val current = editor.value ?: return
        if (isSaving.value) return
        PaycheckSourceFiles.takePersistableRead(appContext, uri)
        viewModelScope.launch {
            val displayName = withContext(Dispatchers.IO) {
                PaycheckSourceFiles.displayName(appContext, uri)
            }
            val copied = withContext(Dispatchers.IO) {
                PaycheckSourceFiles.copyFromUri(appContext, uri, displayName)
            }
            val latest = editor.value ?: return@launch
            if (copied == null) {
                editor.value = latest.copy(attachFailed = true)
                return@launch
            }
            withContext(Dispatchers.IO) {
                latest.sourceFilePath
                    ?.takeIf { it != latest.originalSourceFilePath && it != copied }
                    ?.let { PaycheckSourceFiles.delete(appContext, it) }
            }
            editor.value = latest.copy(
                sourceFilePath = copied,
                sourceFileName = displayName.ifBlank { latest.sourceFileName },
                attachFailed = false,
                fileAvailable = true,
            )
        }
    }

    fun saveEditor() {
        val current = editor.value ?: return
        val error = PaycheckSalaryFields.validate(current.netText)
        if (error != null) {
            editor.value = current.copy(error = error)
            return
        }
        val net = PaycheckSalaryFields.parseAmount(current.netText) ?: return
        viewModelScope.launchExclusive(
            isSaving,
            TAG,
            onError = { editor.value = current.copy(actionErrorRes = R.string.paycheck_save_failed) },
        ) {
            paycheckRepository.updatePaycheck(
                current.paycheck.copy(
                    netAmount = Money.fromDollars(net),
                    sourceFileName = current.sourceFileName,
                    sourceFilePath = current.sourceFilePath,
                ),
            )
            val previousPath = current.originalSourceFilePath
            val newPath = current.sourceFilePath
            if (previousPath != null && previousPath != newPath) {
                withContext(Dispatchers.IO) {
                    PaycheckSourceFiles.delete(appContext, previousPath)
                }
            }
            editor.value = null
        }
    }

    fun deleteEditor() {
        val current = editor.value ?: return
        viewModelScope.launchExclusive(
            isSaving,
            TAG,
            onError = { editor.value = current.copy(actionErrorRes = R.string.paycheck_delete_failed) },
        ) {
            val paths = buildSet {
                current.sourceFilePath?.let { add(it) }
                current.originalSourceFilePath?.let { add(it) }
            }
            paycheckRepository.deletePaycheck(current.paycheck.id)
            withContext(Dispatchers.IO) {
                paths.forEach { path -> PaycheckSourceFiles.delete(appContext, path) }
            }
            editor.value = null
        }
    }

    private fun shiftWeek(delta: Int) {
        val (week, yr) = shiftWeekNumberAndYear(weekNumber.value, year.value, delta)
        weekNumber.value = week
        year.value = yr
        allWeeks.value = false
    }

    private data class JournalSlice(
        val weekNumber: Int,
        val year: Int,
        val weekLabel: String,
        val showAllWeeks: Boolean,
        val searchQuery: String,
        val entries: List<Paycheck>,
        val total: Double,
        val phase: ScreenPhase,
    )

    private companion object {
        const val TAG = "PaycheckJournalVM"
    }
}
