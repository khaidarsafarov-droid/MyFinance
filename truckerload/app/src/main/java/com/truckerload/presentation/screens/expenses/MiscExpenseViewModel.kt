package com.truckerload.presentation.screens.expenses

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.truckerload.R
import com.truckerload.data.repository.LoadRepository
import com.truckerload.data.repository.MiscExpenseRepository
import com.truckerload.data.repository.ScanRepository
import com.truckerload.di.ApplicationScope
import com.truckerload.domain.expense.EXPENSE_PERIODS
import com.truckerload.domain.expense.ExpenseFilter
import com.truckerload.domain.expense.ExpenseListFilter
import com.truckerload.domain.expense.MiscExpenseFields
import com.truckerload.domain.finance.DateWindow
import com.truckerload.domain.finance.ExpenseCategory
import com.truckerload.domain.finance.ExpenseSummary
import com.truckerload.domain.finance.FinanceDates
import com.truckerload.domain.finance.PeriodKind
import com.truckerload.domain.finance.ReimbStatus
import com.truckerload.domain.ingest.ExpenseScanSeed
import com.truckerload.domain.ingest.ScanLinkType
import com.truckerload.domain.model.Load
import com.truckerload.domain.model.MiscExpense
import com.truckerload.domain.money.Money
import com.truckerload.domain.week.WeekStartRuntime
import com.truckerload.presentation.ScreenPhase
import com.truckerload.presentation.reloadList
import com.truckerload.presentation.toPhase
import com.truckerload.presentation.utils.launchExclusive
import com.truckerload.utils.MiscExpenseReceiptStore
import com.truckerload.utils.formatIsoDate
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class MiscExpenseEditorState(
    val id: Int = 0,
    val amountText: String = "",
    val description: String = "",
    val dateIso: String,
    /** Null until the driver picks one (required). */
    val category: ExpenseCategory? = null,
    val reimbStatus: ReimbStatus = ReimbStatus.NONE,
    val loadId: String? = null,
    /** Absolute path for the UI; saved as a bare file name. */
    val receiptPhotoPath: String? = null,
    /** Path already saved in Room; used to avoid deleting it on Cancel. */
    val initialReceiptPhotoPath: String? = null,
    val createdAt: Long = 0L,
    /** File name of the saved scan this new expense came from; linked to the expense on save. */
    val scanFileName: String? = null,
    val error: MiscExpenseFields.Error? = null,
    val actionErrorRes: Int? = null,
)

/** A load the driver can attach an expense to. */
data class ExpenseLoadOption(val id: String, val tripId: String, val dateIso: String)

data class MiscExpenseUiState(
    /** False when there are no expenses at all ("No road expenses yet", no period bar). */
    val hasAny: Boolean = false,
    val filter: ExpenseFilter = ExpenseFilter(),
    val window: DateWindow? = null,
    val summary: ExpenseSummary? = null,
    val rows: List<MiscExpense> = emptyList(),
    val loadRefs: Map<String, String> = emptyMap(),
    val loadOptions: List<ExpenseLoadOption> = emptyList(),
    val editor: MiscExpenseEditorState? = null,
    val confirmDeleteId: Int? = null,
    val isSaving: Boolean = false,
    val searchOpen: Boolean = false,
    val viewerPath: String? = null,
    val phase: ScreenPhase = ScreenPhase.Loading,
)

sealed interface MiscExpenseEvent {
    data class Deleted(val id: Int) : MiscExpenseEvent
}

@HiltViewModel
class MiscExpenseViewModel @Inject constructor(
    private val repository: MiscExpenseRepository,
    private val scanRepository: ScanRepository,
    loadRepository: LoadRepository,
    @param:ApplicationContext private val appContext: Context,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) : ViewModel() {

    private val editor = MutableStateFlow<MiscExpenseEditorState?>(null)
    private val confirmDeleteId = MutableStateFlow<Int?>(null)
    private val isSaving = MutableStateFlow(false)
    private val reload = MutableStateFlow(0)
    private val filter = MutableStateFlow(ExpenseFilter())
    private val ui = MutableStateFlow(Chrome())
    private val pendingDeletes = MutableStateFlow<Map<Int, MiscExpense>>(emptyMap())
    private val entriesResult = reload.reloadList { repository.observeAll() }
    private val loads: Flow<List<Load>> = loadRepository.getAllLoads().catch { emit(emptyList()) }
    private val events = Channel<MiscExpenseEvent>(Channel.BUFFERED)
    val expenseEvents: Flow<MiscExpenseEvent> = events.receiveAsFlow()

    private val sources = combine(entriesResult, loads, pendingDeletes) { result, loadList, pending ->
        Sources(result.map { rows -> rows.filter { it.id !in pending } }, loadList)
    }

    private val forms = combine(editor, confirmDeleteId, isSaving, ui) { e, d, s, c -> Forms(e, d, s, c) }

    val uiState: StateFlow<MiscExpenseUiState> = combine(sources, filter, forms) { src, f, form ->
        build(src, f, form)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = MiscExpenseUiState(),
    )

    private fun build(src: Sources, f: ExpenseFilter, form: Forms): MiscExpenseUiState {
        val entries = src.expenses.getOrDefault(emptyList())
        val refs = src.loads.associate { it.id to it.tripId }
        val view = ExpenseListFilter.view(f, entries, refs, LocalDate.now(), WeekStartRuntime.loads.javaDayOfWeek)
        return MiscExpenseUiState(
            hasAny = entries.isNotEmpty(),
            filter = f,
            window = view.window,
            summary = view.periodSummary,
            rows = view.rows,
            loadRefs = refs,
            loadOptions = src.loads
                .sortedByDescending { it.date }
                .take(MAX_LOAD_OPTIONS)
                .map { ExpenseLoadOption(it.id, it.tripId, it.date.take(ISO_LEN)) },
            editor = form.editor,
            confirmDeleteId = form.deleteId,
            isSaving = form.saving,
            searchOpen = form.chrome.searchOpen,
            viewerPath = form.chrome.viewerPath,
            phase = src.expenses.toPhase(entries.isEmpty()),
        )
    }

    fun retry() {
        reload.value += 1
    }

    fun selectPeriod(kind: PeriodKind) {
        if (kind !in EXPENSE_PERIODS) return
        filter.update { it.copy(kind = kind, offset = 0) }
    }

    fun stepPeriod(delta: Int) {
        filter.update { f -> f.copy(offset = (f.offset + delta).coerceAtMost(0)) }
    }

    fun selectCategory(category: ExpenseCategory?) = filter.update { it.copy(category = category) }

    fun togglePendingOnly() = filter.update { it.copy(pendingOnly = !it.pendingOnly) }

    fun setQuery(text: String) = filter.update { it.copy(query = text) }

    fun clearFilters() = filter.update { it.copy(category = null, pendingOnly = false, query = "", offset = 0) }

    fun toggleSearch() {
        val open = !ui.value.searchOpen
        ui.update { it.copy(searchOpen = open) }
        if (!open) setQuery("")
    }

    fun openViewer(path: String) = ui.update { it.copy(viewerPath = path) }

    fun closeViewer() = ui.update { it.copy(viewerPath = null) }

    fun receiptPath(expense: MiscExpense): String? = MiscExpenseReceiptStore.pathOf(appContext, expense.receiptFileName)

    fun receiptOnDisk(expense: MiscExpense): Boolean {
        val file = MiscExpenseReceiptStore.resolve(appContext, expense.receiptFileName)
        return file?.isFile == true
    }

    fun openNew() {
        editor.value = MiscExpenseEditorState(dateIso = formatIsoDate(System.currentTimeMillis()))
    }

    fun openNewWithReceipt(path: String) {
        editor.value = MiscExpenseEditorState(
            dateIso = formatIsoDate(System.currentTimeMillis()),
            receiptPhotoPath = path,
        )
    }

    /**
     * Scan -> expense: the receipt read by [ExpenseScanSeed] fills amount, date, category and
     * vendor; a lumper receipt starts as "Pending reimbursement". Every field stays editable.
     */
    fun openNewFromScan(path: String, seed: ExpenseScanSeed, scanFileName: String?) {
        val category = seed.categoryKey?.let(ExpenseCategory::fromKey)
        editor.value = MiscExpenseEditorState(
            amountText = seed.totalCents?.let { Money(it).formatPlain() }.orEmpty(),
            description = seed.vendor.orEmpty(),
            dateIso = seed.date?.takeIf { it.isNotBlank() } ?: formatIsoDate(System.currentTimeMillis()),
            category = category,
            reimbStatus = if (seed.reimbursable) ReimbStatus.PENDING else ReimbStatus.NONE,
            receiptPhotoPath = path,
            scanFileName = scanFileName,
        )
    }

    fun openExisting(expense: MiscExpense) {
        val path = receiptPath(expense)
        editor.value = MiscExpenseEditorState(
            id = expense.id,
            amountText = expense.amount.formatPlain(),
            description = expense.description,
            dateIso = expense.date,
            category = expense.category,
            reimbStatus = expense.reimbStatus,
            loadId = expense.loadId,
            receiptPhotoPath = path,
            initialReceiptPhotoPath = path,
            createdAt = expense.createdAt,
        )
    }

    /** Clears a receipt whose file is gone from the device ("Photo missing" -> Remove). */
    fun removeMissingReceipt(expense: MiscExpense) {
        viewModelScope.launch {
            repository.upsert(expense.copy(receiptFileName = null, updatedAt = System.currentTimeMillis()))
        }
    }

    fun dismissEditor() {
        if (isSaving.value) return
        val current = editor.value
        editor.value = null
        confirmDeleteId.value = null
        if (current != null) {
            viewModelScope.launch {
                repository.discardUnsavedReceipt(
                    currentPath = current.receiptPhotoPath,
                    initialPath = current.initialReceiptPhotoPath,
                )
            }
        }
    }

    fun updateEditor(transform: (MiscExpenseEditorState) -> MiscExpenseEditorState) {
        val current = editor.value ?: return
        val next = transform(current)
        val keptAmountError = current.error == MiscExpenseFields.Error.AMOUNT &&
            MiscExpenseFields.parseAmount(next.amountText) == null
        editor.value = next.copy(
            error = if (keptAmountError) MiscExpenseFields.Error.AMOUNT else null,
            actionErrorRes = null,
        )
    }

    fun save() {
        val current = editor.value ?: return
        val error = MiscExpenseFields.validate(
            current.amountText,
            current.description,
            current.dateIso,
            current.category,
        )
        if (error != null) {
            editor.value = current.copy(error = error)
            return
        }
        val amount = MiscExpenseFields.parseAmount(current.amountText) ?: return
        val category = current.category ?: return
        val now = System.currentTimeMillis()
        viewModelScope.launchExclusive(
            isSaving,
            TAG,
            onError = { editor.value = current.copy(actionErrorRes = R.string.misc_expense_save_failed) },
        ) {
            val savedId = repository.upsert(
                MiscExpense(
                    id = current.id,
                    amount = Money.fromDollars(amount),
                    description = current.description.trim(),
                    date = current.dateIso.trim(),
                    receiptFileName = FinanceDates.receiptName(current.receiptPhotoPath),
                    // createdAt is kept on edit; only updatedAt moves.
                    createdAt = current.createdAt.takeIf { it > 0L } ?: now,
                    updatedAt = now,
                    category = category,
                    reimbStatus = current.reimbStatus,
                    loadId = current.loadId,
                ),
            )
            current.scanFileName?.let { name ->
                scanRepository.linkEntityByFileName(name, ScanLinkType.EXPENSE, savedId.toString())
            }
            editor.value = null
            confirmDeleteId.value = null
        }
    }

    /** Confirm first (sheet row or swipe-left). */
    fun requestDelete(id: Int? = editor.value?.id) {
        confirmDeleteId.value = id?.takeIf { it > 0 } ?: return
    }

    fun dismissDeleteConfirm() {
        confirmDeleteId.value = null
    }

    /** Soft delete: the row hides now and leaves Room only when the Undo window ends. */
    fun confirmDelete() {
        val id = confirmDeleteId.value ?: return
        confirmDeleteId.value = null
        editor.value = null
        viewModelScope.launch {
            val row = repository.getAllOnce().firstOrNull { it.id == id } ?: return@launch
            pendingDeletes.update { it + (id to row) }
            events.trySend(MiscExpenseEvent.Deleted(id))
        }
    }

    fun undoDelete(id: Int) = pendingDeletes.update { it - id }

    fun commitDelete(id: Int) {
        if (pendingDeletes.value[id] == null) return
        applicationScope.launch {
            repository.delete(id)
            pendingDeletes.update { it - id }
        }
    }

    override fun onCleared() {
        // Leaving the screen inside the Undo window still deletes for real (process death keeps the row).
        val pending = pendingDeletes.value.keys
        if (pending.isNotEmpty()) applicationScope.launch { pending.forEach { repository.delete(it) } }
    }

    private data class Sources(val expenses: Result<List<MiscExpense>>, val loads: List<Load>)

    private data class Chrome(val searchOpen: Boolean = false, val viewerPath: String? = null)

    @Suppress("MaxLineLength")
    private data class Forms(val editor: MiscExpenseEditorState?, val deleteId: Int?, val saving: Boolean, val chrome: Chrome)

    private companion object {
        const val TAG = "MiscExpenseVM"
        const val STOP_TIMEOUT_MS = 5_000L
        const val MAX_LOAD_OPTIONS = 60
        const val ISO_LEN = 10
    }
}

/** Receipt state of one card, resolved off the composition by the caller. */
data class ExpenseReceiptUi(val path: String?, val onDisk: Boolean)
