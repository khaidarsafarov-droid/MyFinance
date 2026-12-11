package com.truckerload.presentation.screens.goal

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.truckerload.data.preferences.GoalPlanPrefs
import com.truckerload.data.preferences.WeeklyProfitGoalStore
import com.truckerload.data.repository.DieselRepository
import com.truckerload.data.repository.LoadRepository
import com.truckerload.domain.finance.DateWindow
import com.truckerload.domain.finance.FinanceMetrics
import com.truckerload.domain.goal.DayLoadShare
import com.truckerload.domain.goal.DayPlanRow
import com.truckerload.domain.goal.GoalViewMode
import com.truckerload.domain.goal.GoalWeekRecord
import com.truckerload.domain.goal.GoalWeekSelection
import com.truckerload.domain.goal.WeeklyGoalProgress
import com.truckerload.domain.money.Money
import com.truckerload.domain.ux.UxMotivation
import com.truckerload.domain.week.WeekStartRuntime
import com.truckerload.sync.GoalNudgeWorker
import com.truckerload.utils.AppTime
import com.truckerload.utils.getCurrentWeekNumberAndYear
import com.truckerload.widget.WidgetDataUpdater
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** Goal form failure. The screen formats it with stringResource, not the system locale. */
enum class GoalInputError {
    /** Blank or unreadable. */
    EnterAmount,

    /** Parsed, but not greater than zero. */
    NotPositive,

    /** The goal store rejected the write after validation. */
    SaveFailed,
}

data class WeeklyGoalUiState(
    val progress: WeeklyGoalProgress? = null,
    val goalInput: String = "",
    val isEditingGoal: Boolean = false,
    val isSavingGoal: Boolean = false,
    val goalError: GoalInputError? = null,
    val isLoading: Boolean = true,
    val suggestedGoals: List<Double> = UxMotivation.suggestedWeeklyGoals(),
    /** Null until the enter transition has settled. */
    val dayPlan: List<DayPlanRow>? = null,
    /** Closed reporting week gross, for the empty-state "based on last week" line. */
    val lastWeekGross: Double = 0.0,
    /** Gross vs after-diesel basis, this week's diesel and weekly fixed costs. */
    val basis: GoalBasisUi = GoalBasisUi(),
    val fixedCostsInput: String = "",
    /** Day loads, week history and work-day count for the P2 tools. */
    val tools: GoalPlanToolsUi = GoalPlanToolsUi(),
    /** False while browsing a closed week. That week is stats only. */
    val viewingCurrentWeek: Boolean = true,
)

/**
 * Local-First goal tower: day plan splits gross over PU→finish; header keeps
 * the reporting week. Room → WeeklyGoalCalculator → UI + widget.
 */
@HiltViewModel
class GoalViewModel @Inject constructor(
    private val loadRepository: LoadRepository,
    private val goalStore: WeeklyProfitGoalStore,
    private val dieselRepository: DieselRepository,
    private val financeRecords: com.truckerload.data.repository.FinanceRecordsRepository,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    private val planPrefs = GoalPlanPrefs(appContext)

    /**
     * Null follows the clock. A pinned week is always in the past, so the
     * forward arrow stops on the current week (same rule as the iOS goal tab).
     */
    private val selectedWeek = MutableStateFlow<Pair<Int, Int>?>(null)

    /** Цель на неделю (DataStore, сохраняется между сессиями). */
    val weeklyGoal: StateFlow<Double> = goalStore.goalAmount

    /**
     * One journal subscription. Progress and the day plan are derived from
     * that list so date / stop / week-start edits recompute without a SQL
     * weekday query. Sharing stops five seconds after the last collector leaves.
     */
    private val goalFeed: StateFlow<GoalFeed> = combine(
        loadRepository.watchLoads(),
        goalStore.goalAmount,
        loadRepository.watchCurrentWeekYieldSnapshot(),
        combine(WeekStartRuntime.revision, selectedWeek) { _, week -> week },
        combine(dieselRepository.getAllDiesel(), planPrefs.offDays, ::Pair),
    ) { loads, goal, sqlYield, selected, (diesel, offDays) ->
        assembleGoalWeek(
            GoalWeekInputs(
                loads = loads,
                goal = goal,
                sqlYield = sqlYield,
                selectedWeek = selected,
                diesel = diesel,
                offDays = offDays,
            ),
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GoalFeed())

    /** Текущий гросс за неделю из Room. */
    val currentGross: StateFlow<Double> = goalFeed
        .map { it.progress?.currentGross?.cents?.div(100.0) ?: 0.0 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0.0)

    /** Прогресс 0.0 … 1.0 для графиков и виджета. */
    val progressPercentage: StateFlow<Float> = combine(currentGross, weeklyGoal) { current, goal ->
        if (goal <= 0) 0f else (current / goal).toFloat().coerceIn(0f, 1f)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0f)

    /** Сколько гросса нужно в день до конца недели. */
    val dailyPaceNeeded: StateFlow<Double> = goalFeed
        .map { it.progress?.dailyTargetNeeded?.cents?.div(100.0) ?: 0.0 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0.0)

    val daysRemaining: StateFlow<Int> = goalFeed
        .map { it.progress?.daysRemainingInWeek ?: 0 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** Фактический $/день (PU → DEL). */
    val actualDailyYield: StateFlow<Double> = goalFeed
        .map { it.progress?.actualDailyYield?.cents?.div(100.0) ?: 0.0 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0.0)

    val goalProgress: StateFlow<WeeklyGoalProgress?> = goalFeed
        .map { it.progress }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _uiState = MutableStateFlow(WeeklyGoalUiState())
    val uiState: StateFlow<WeeklyGoalUiState> = _uiState.asStateFlow()

    /** Stays false during the tab transition so the day list does not paint on the first frame. */
    private val motionReady = MutableStateFlow(false)

    fun onMotionSettled() {
        motionReady.value = true
    }

    init {
        // Thursday / Saturday pushes start once the driver has used the goal tab (KEEP = idempotent).
        runCatching { GoalNudgeWorker.schedule(appContext) }
        viewModelScope.launch {
            combine(
                motionReady,
                goalFeed,
                planPrefs.viewMode,
                planPrefs.fixedCosts,
                financeRecords.observe(),
            ) { ready, feed, mode, fixed, records ->
                FeedSnapshot(ready, feed, mode, fixed, feed.progress?.let { weekNet(records, it) } ?: Money.ZERO)
            }.collect { snap ->
                val (ready, feed) = snap
                val progress = feed.progress
                _uiState.update {
                    val editingGoal = it.isEditingGoal && feed.viewingCurrentWeek
                    it.copy(
                        progress = progress,
                        goalInput = if (editingGoal) {
                            it.goalInput
                        } else {
                            progress?.let { p -> formatGoalInput(p.targetAmount.cents / 100.0) }.orEmpty()
                        },
                        isEditingGoal = editingGoal,
                        isLoading = progress == null,
                        suggestedGoals = UxMotivation.suggestedWeeklyGoals(feed.closedWeekGross),
                        lastWeekGross = feed.closedWeekGross,
                        tools = feed.tools,
                        viewingCurrentWeek = feed.viewingCurrentWeek,
                        basis = GoalBasisUi(
                            mode = snap.mode,
                            weekDiesel = feed.weekDiesel,
                            weekNet = snap.weekNet,
                            fixedCosts = Money.fromDollars(snap.fixed),
                            nudgesOn = planPrefs.nudgesEnabled.value,
                        ),
                        dayPlan = if (ready) feed.dayPlan else it.dayPlan,
                    )
                }
            }
        }
    }

    /** One reporting week back, or forward until the current week. */
    fun stepWeek(delta: Int) {
        val current = getCurrentWeekNumberAndYear()
        val next = GoalWeekSelection.step(selectedWeek.value, delta, current)
        selectedWeek.value = next
        if (next != null) {
            _uiState.update { it.copy(isEditingGoal = false, goalError = null) }
        }
    }

    fun backToCurrentWeek() {
        selectedWeek.value = null
    }

    fun startEditingGoal() {
        if (!_uiState.value.viewingCurrentWeek) return
        val current = _uiState.value.progress?.targetAmount?.let { it.cents / 100.0 } ?: goalStore.getGoal()
        _uiState.update {
            it.copy(
                isEditingGoal = true,
                goalInput = formatGoalInput(current),
                fixedCostsInput = formatGoalInput(planPrefs.fixedCosts.value),
                goalError = null,
            )
        }
    }

    fun setViewMode(mode: GoalViewMode) = planPrefs.setViewMode(mode)

    fun setNudgesEnabled(on: Boolean) {
        planPrefs.setNudgesEnabled(on)
        _uiState.update { it.copy(basis = it.basis.copy(nudgesOn = on)) }
    }

    fun toggleOffDay(date: LocalDate) {
        if (!_uiState.value.viewingCurrentWeek) return
        planPrefs.toggleOffDay(date, AppTime.localDate())
    }

    fun onFixedCostsInputChange(value: String) {
        _uiState.update { it.copy(fixedCostsInput = WeeklyGoalInputValidator.sanitize(value)) }
    }

    fun applySuggestedGoal(amount: Double) {
        if (!_uiState.value.viewingCurrentWeek) return
        _uiState.update {
            it.copy(
                isEditingGoal = true,
                goalInput = formatGoalInput(amount),
                goalError = null,
            )
        }
    }

    fun cancelEditingGoal() {
        val current = _uiState.value.progress?.targetAmount?.let { it.cents / 100.0 } ?: goalStore.getGoal()
        _uiState.update {
            it.copy(isEditingGoal = false, goalInput = formatGoalInput(current), goalError = null)
        }
    }

    fun onGoalInputChange(value: String) {
        _uiState.update {
            it.copy(goalInput = WeeklyGoalInputValidator.sanitize(value), goalError = null)
        }
    }

    /** One-tap goal chip in the empty state: saves without opening the editor. */
    fun saveGoalAmount(amount: Double) {
        if (!_uiState.value.viewingCurrentWeek) return
        if (amount <= 0.0 || _uiState.value.isSavingGoal) return
        persistGoal(amount)
    }

    fun saveGoal() {
        if (!_uiState.value.viewingCurrentWeek) return
        val parsed = WeeklyGoalInputValidator.parseGoalAmount(_uiState.value.goalInput)
        when {
            parsed == null -> _uiState.update { it.copy(goalError = GoalInputError.EnterAmount) }
            parsed <= 0.0 -> _uiState.update { it.copy(goalError = GoalInputError.NotPositive) }
            else -> persistGoal(parsed)
        }
    }

    private fun persistGoal(parsed: Double) {
        if (parsed <= 0.0) {
            _uiState.update { it.copy(goalError = GoalInputError.NotPositive) }
            return
        }
        val fixedCosts = pendingFixedCosts()
        _uiState.update { it.copy(isSavingGoal = true, goalError = null) }
        viewModelScope.launch {
            goalStore.save(parsed).fold(
                onSuccess = {
                    if (fixedCosts != null) planPrefs.setFixedCosts(fixedCosts)
                    WidgetDataUpdater.updateWidgetData(appContext)
                    _uiState.update {
                        it.copy(isSavingGoal = false, isEditingGoal = false, goalError = null)
                    }
                },
                onFailure = {
                    _uiState.update {
                        it.copy(isSavingGoal = false, goalError = GoalInputError.SaveFailed)
                    }
                },
            )
        }
    }

    /** Blank fixed costs become zero. An unparseable value is left untouched. */
    private fun pendingFixedCosts(): Double? {
        if (!_uiState.value.isEditingGoal) return null
        val raw = _uiState.value.fixedCostsInput
        return if (raw.isBlank()) 0.0 else WeeklyGoalInputValidator.parseGoalAmount(raw)
    }

    @Suppress("MaxLineLength")
    private data class FeedSnapshot(val ready: Boolean, val feed: GoalFeed, val mode: GoalViewMode, val fixed: Double, val weekNet: Money)

    /** Est. Operating Net of the week on screen (same rules as Home and My numbers). */
    private fun weekNet(records: com.truckerload.domain.finance.FinanceRecords, progress: WeeklyGoalProgress): Money {
        val (start, end, _) = com.truckerload.utils.getWeekRange(progress.weekNumber, progress.year)
        val window = DateWindow(LocalDate.parse(start), LocalDate.parse(end))
        return Money.fromCents(FinanceMetrics.totals(records, window).estOperatingNetCents)
    }

    private fun formatGoalInput(amount: Double): String = when {
        amount <= 0 -> ""
        amount % 1.0 == 0.0 -> amount.toLong().toString()
        else -> amount.toString()
    }
}

/** Header money basis (Gemini Goal review: "Gross / After diesel" + breakeven). */
data class GoalBasisUi(
    val mode: GoalViewMode = GoalViewMode.GROSS,
    val weekDiesel: Money = Money.ZERO,
    /** Week Est. Operating Net for "After all costs". */
    val weekNet: Money = Money.ZERO,
    /** Weekly fixed truck costs; zero = breakeven mark off. */
    val fixedCosts: Money = Money.ZERO,
    /** Thursday / Saturday goal pushes. */
    val nudgesOn: Boolean = true,
)

/** P2 tools: loads behind each day, closed-week history, work days in the week. */
data class GoalPlanToolsUi(
    val dayLoads: Map<LocalDate, List<DayLoadShare>> = emptyMap(),
    val history: List<GoalWeekRecord> = emptyList(),
    val workDays: Int = 7,
)
