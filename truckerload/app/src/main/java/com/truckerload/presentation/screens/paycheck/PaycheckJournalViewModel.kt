package com.truckerload.presentation.screens.paycheck

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.truckerload.data.repository.LoadRepository
import com.truckerload.data.repository.PaycheckRepository
import com.truckerload.di.ApplicationScope
import com.truckerload.domain.model.Paycheck
import com.truckerload.domain.model.PaycheckJournalFilter
import com.truckerload.domain.money.Money
import com.truckerload.domain.paycheck.PaycheckLoadCheck
import com.truckerload.domain.paycheck.PaycheckMissingWeeks
import com.truckerload.domain.paycheck.PaycheckPeriod
import com.truckerload.domain.paycheck.PaycheckPeriodFilter
import com.truckerload.domain.paycheck.PaycheckPeriodSelection
import com.truckerload.domain.paycheck.PaycheckSummary
import com.truckerload.domain.paycheck.PaycheckWeekKey
import com.truckerload.domain.paycheck.WeekLoads
import com.truckerload.presentation.ScreenPhase
import com.truckerload.presentation.reloadList
import com.truckerload.presentation.toPhase
import com.truckerload.utils.PaycheckSourceFiles
import com.truckerload.utils.getCurrentWeekNumberAndYear
import com.truckerload.utils.getWeekRange
import com.truckerload.utils.shiftWeekNumberAndYear
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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
import java.time.YearMonth
import javax.inject.Inject

/** A paycheck card plus its comparison with the loads of its week. */
data class PaycheckRow(val paycheck: Paycheck, val loadCheck: PaycheckLoadCheck?)

/** The newest completed week without a paycheck. */
data class PaycheckMissingBanner(
    val week: PaycheckWeekKey,
    val weekStartDate: String,
    val weekEndDate: String,
    val loads: WeekLoads?,
    val moreCount: Int,
)

data class PaycheckJournalUiState(
    val selection: PaycheckPeriodSelection,
    val canStepNext: Boolean = false,
    val searchOpen: Boolean = false,
    val searchQuery: String = "",
    val rows: List<PaycheckRow> = emptyList(),
    val summary: PaycheckSummary = PaycheckSummary.EMPTY,
    val missing: PaycheckMissingBanner? = null,
    val hasAnyPaycheck: Boolean = false,
    val detail: PaycheckRow? = null,
    val detailFileAvailable: Boolean = false,
    val isSaving: Boolean = false,
    val phase: ScreenPhase = ScreenPhase.Loading,
)

sealed interface PaycheckJournalEvent {
    /** Show "Deleted" with Undo; the row is gone from the list but not yet from the database. */
    data class Deleted(val id: Int) : PaycheckJournalEvent
}

private typealias WeekLoadMap = Map<PaycheckWeekKey, WeekLoads>

@HiltViewModel
class PaycheckJournalViewModel @Inject constructor(
    private val paycheckRepository: PaycheckRepository,
    loadRepository: LoadRepository,
    @param:ApplicationContext private val appContext: Context,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) : ViewModel() {

    private val today: LocalDate = LocalDate.now()
    private val initialWeek = getCurrentWeekNumberAndYear().let { PaycheckWeekKey(it.first, it.second) }
    private val selection = MutableStateFlow(
        PaycheckPeriodSelection(PaycheckPeriod.YTD, YearMonth.from(today), initialWeek),
    )
    private val search = MutableStateFlow(SearchState())
    private val pendingDeletes = MutableStateFlow<Map<Int, Paycheck>>(emptyMap())
    private val detailId = MutableStateFlow<Int?>(null)
    private val detailFileAvailable = MutableStateFlow(false)
    private val isSaving = MutableStateFlow(false)
    private val reload = MutableStateFlow(0)
    private val paychecks = reload.reloadList { paycheckRepository.getAllPaychecks() }
    private val weekLoads: Flow<WeekLoadMap> = loadRepository.watchWeeklyLoadTotals()
        .map { rows ->
            rows.associate { row ->
                PaycheckWeekKey(row.weekNumber, row.year) to WeekLoads(row.loadCount, Money.fromCents(row.gross))
            }
        }
        .catch { emit(emptyMap()) }
    private val offDuty = paycheckRepository.watchOffDutyWeeks().map { it.toSet() }.catch { emit(emptySet()) }
    private val events = Channel<PaycheckJournalEvent>(Channel.BUFFERED)
    val journalEvents: Flow<PaycheckJournalEvent> = events.receiveAsFlow()

    val editor = PaycheckEditorController(viewModelScope, paycheckRepository, appContext, isSaving)

    private val sources = combine(paychecks, weekLoads, offDuty, pendingDeletes) { result, loads, off, pending ->
        Sources(result.map { list -> list.filter { it.id !in pending } }, loads, off)
    }

    val uiState: StateFlow<PaycheckJournalUiState> = combine(
        sources,
        selection,
        search,
        combine(detailId, detailFileAvailable, ::DetailState),
        isSaving,
    ) { src, sel, query, detailState, saving ->
        build(src, sel, query, detailState, saving)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = PaycheckJournalUiState(selection = selection.value),
    )

    private fun build(
        src: Sources,
        sel: PaycheckPeriodSelection,
        query: SearchState,
        detailState: DetailState,
        saving: Boolean,
    ): PaycheckJournalUiState {
        val all = src.paychecks.getOrDefault(emptyList())
        val scoped = PaycheckPeriodFilter.inPeriod(all, sel, today)
        val visible = PaycheckJournalFilter.matching(scoped, if (query.open) query.text else "")
        val rows = visible.map { PaycheckRow(it, PaycheckLoadCheck.of(it, src.loads)) }
        val detail = detailState.id?.let { id -> all.firstOrNull { it.id == id } }
            ?.let { PaycheckRow(it, PaycheckLoadCheck.of(it, src.loads)) }
        return PaycheckJournalUiState(
            selection = sel,
            canStepNext = canStepNext(sel),
            searchOpen = query.open,
            searchQuery = query.text,
            rows = if (src.paychecks.isSuccess) rows else emptyList(),
            summary = PaycheckSummary.of(visible),
            missing = missingBanner(all, src),
            hasAnyPaycheck = all.isNotEmpty(),
            detail = detail,
            detailFileAvailable = detailState.fileAvailable,
            isSaving = saving,
            phase = src.paychecks.toPhase(visible.isEmpty()),
        )
    }

    private fun missingBanner(all: List<Paycheck>, src: Sources): PaycheckMissingBanner? {
        val current = getCurrentWeekNumberAndYear().let { PaycheckWeekKey(it.first, it.second) }
        val missing = PaycheckMissingWeeks.find(
            paychecks = all,
            offDutyWeekStarts = src.offDuty,
            current = current,
            previous = { week -> shiftWeekNumberAndYear(week.weekNumber, week.year, -1).toWeekKey() },
            weekStart = { week -> getWeekRange(week.weekNumber, week.year).first },
        )
        val newest = missing.firstOrNull() ?: return null
        val (start, end, _) = getWeekRange(newest.weekNumber, newest.year)
        return PaycheckMissingBanner(newest, start, end, src.loads[newest], missing.size - 1)
    }

    fun retry() {
        reload.value += 1
    }

    fun selectPeriod(period: PaycheckPeriod) = selection.update { it.copy(period = period) }

    fun stepPeriod(delta: Int) = selection.update { sel ->
        if (delta > 0 && !canStepNext(sel)) sel else sel.stepped(delta)
    }

    private fun canStepNext(sel: PaycheckPeriodSelection): Boolean {
        val nowMonth = YearMonth.from(today)
        return sel.canStepForward(nowMonth, initialWeek)
    }

    private fun PaycheckPeriodSelection.stepped(delta: Int): PaycheckPeriodSelection = when (period) {
        PaycheckPeriod.WEEK -> copy(week = shiftWeekNumberAndYear(week.weekNumber, week.year, delta).toWeekKey())
        PaycheckPeriod.MONTH, PaycheckPeriod.QUARTER -> shiftMonths(delta)
        else -> this
    }

    fun toggleSearch() = search.update { SearchState(open = !it.open, text = if (it.open) "" else it.text) }

    fun setSearchQuery(value: String) = search.update { it.copy(text = value) }

    fun openDetail(paycheck: Paycheck) {
        detailId.value = paycheck.id
        detailFileAvailable.value = false
        viewModelScope.launch(Dispatchers.IO) {
            detailFileAvailable.value = PaycheckSourceFiles.exists(appContext, paycheck.sourceFilePath)
        }
    }

    fun closeDetail() {
        detailId.value = null
    }

    fun editFromDetail() {
        val row = uiState.value.detail ?: return
        detailId.value = null
        editor.open(row.paycheck)
    }

    fun markOffDuty(weekStartDate: String) {
        viewModelScope.launch { paycheckRepository.markOffDuty(weekStartDate) }
    }

    /** Hides the row now; [commitDelete] (snackbar timeout) removes it, [undoDelete] brings it back. */
    fun delete(paycheck: Paycheck) {
        detailId.value = null
        pendingDeletes.update { it + (paycheck.id to paycheck) }
        events.trySend(PaycheckJournalEvent.Deleted(paycheck.id))
    }

    fun undoDelete(id: Int) = pendingDeletes.update { it - id }

    fun commitDelete(id: Int) {
        val paycheck = pendingDeletes.value[id] ?: return
        applicationScope.launch {
            paycheckRepository.deletePaycheck(paycheck.id)
            pendingDeletes.update { it - id }
        }
    }

    /** Paychecks shown right now (period + search), for the accountant export. */
    fun exportRows(): List<Paycheck> = uiState.value.rows.map { it.paycheck }

    override fun onCleared() {
        // Leaving the screen inside the Undo window still deletes for real.
        val pending = pendingDeletes.value.keys
        if (pending.isNotEmpty()) {
            applicationScope.launch { pending.forEach { paycheckRepository.deletePaycheck(it) } }
        }
    }

    private fun Pair<Int, Int>.toWeekKey() = PaycheckWeekKey(first, second)

    private data class SearchState(val open: Boolean = false, val text: String = "")

    private data class Sources(val paychecks: Result<List<Paycheck>>, val loads: WeekLoadMap, val offDuty: Set<String>)

    private data class DetailState(val id: Int?, val fileAvailable: Boolean)

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
