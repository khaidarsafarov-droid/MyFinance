package com.truckerload.presentation.screens.goal

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.truckerload.data.preferences.GoalPlanPrefs
import com.truckerload.data.preferences.WeeklyProfitGoalStore
import com.truckerload.data.repository.DieselRepository
import com.truckerload.data.repository.LoadRepository
import com.truckerload.domain.goal.ClosedWeekGross
import com.truckerload.domain.goal.DayLoadShare
import com.truckerload.domain.goal.DayPlanRow
import com.truckerload.domain.goal.GoalPlanTools
import com.truckerload.domain.goal.GoalViewMode
import com.truckerload.domain.goal.GoalWeekRecord
import com.truckerload.domain.goal.GoalWorkDays
import com.truckerload.domain.goal.WeeklyDayAllocation
import com.truckerload.domain.goal.WeeklyDayPlan
import com.truckerload.domain.goal.WeeklyGoalCalculator
import com.truckerload.domain.goal.WeeklyGoalProgress
import com.truckerload.domain.model.Load
import com.truckerload.domain.money.Money
import com.truckerload.domain.ux.UxMotivation
import com.truckerload.domain.week.WeekStartRuntime
import com.truckerload.sync.GoalNudgeWorker
import com.truckerload.utils.AppTime
import com.truckerload.utils.getPreviousWeekNumberAndYear
import com.truckerload.utils.getWeekRange
import com.truckerload.utils.shiftWeekNumberAndYear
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

data class WeeklyGoalUiState(
    val progress: WeeklyGoalProgress? = null,
    val goalInput: String = "",
    val isEditingGoal: Boolean = false,
    val isSavingGoal: Boolean = false,
    val goalError: String? = null,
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
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    private val planPrefs = GoalPlanPrefs(appContext)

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
        WeekStartRuntime.revision,
        combine(dieselRepository.getAllDiesel(), planPrefs.offDays, ::Pair),
    ) { loads, goal, sqlYield, _, (diesel, offDays) ->
        val today = AppTime.localDate()
        val target = Money.fromDollars(goal)
        val rawProgress = WeeklyGoalCalculator.calculateCurrentWeek(target, loads, sqlYield)
        val (start, end, _) = getWeekRange(rawProgress.weekNumber, rawProgress.year)
        val weekStart = LocalDate.parse(start)
        val weekEnd = LocalDate.parse(end)
        val progress = GoalWorkDays.adjust(rawProgress, weekStart, today, offDays)
        val dayPlan = WeeklyDayPlan.rows(
            weekStart = weekStart,
            today = today,
            grossCentsByDate = WeeklyDayAllocation.centsByDateInRange(loads, weekStart, weekEnd),
            dailyPlanNorm = WeeklyDayPlan.dailyNorm(target, GoalWorkDays.workDays(weekStart, offDays)),
            targetAmount = target,
            offDates = offDays,
        )
        val (closedWeek, closedYear) = getPreviousWeekNumberAndYear()
        GoalFeed(
            progress = progress,
            closedWeekGross = ClosedWeekGross.dollars(loads, closedWeek, closedYear),
            dayPlan = dayPlan,
            weekDiesel = diesel
                .filter { it.weekNumber == progress.weekNumber && it.year == progress.year }
                .fold(Money.ZERO) { acc, fill -> acc + fill.totalAmount },
            tools = GoalPlanToolsUi(
                dayLoads = GoalPlanTools.sharesByDate(loads, weekStart, weekEnd),
                history = weekHistory(loads, progress, target),
                workDays = GoalWorkDays.workDays(weekStart, offDays),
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
            ) { ready, feed, mode, fixed -> FeedSnapshot(ready, feed, mode, fixed) }.collect { snap ->
                val (ready, feed) = snap
                val progress = feed.progress
                _uiState.update {
                    it.copy(
                        progress = progress,
                        goalInput = if (it.isEditingGoal) {
                            it.goalInput
                        } else {
                            progress?.let { p -> formatGoalInput(p.targetAmount.cents / 100.0) }.orEmpty()
                        },
                        isLoading = progress == null,
                        suggestedGoals = UxMotivation.suggestedWeeklyGoals(feed.closedWeekGross),
                        lastWeekGross = feed.closedWeekGross,
                        tools = feed.tools,
                        basis = GoalBasisUi(
                            mode = snap.mode,
                            weekDiesel = feed.weekDiesel,
                            fixedCosts = Money.fromDollars(snap.fixed),
                            nudgesOn = planPrefs.nudgesEnabled.value,
                        ),
                        dayPlan = if (ready) feed.dayPlan else it.dayPlan,
                    )
                }
            }
        }
    }

    fun startEditingGoal() {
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

    fun toggleOffDay(date: LocalDate) = planPrefs.toggleOffDay(date, AppTime.localDate())

    /** Last closed weeks, newest first, judged against the current goal. */
    private fun weekHistory(loads: List<Load>, progress: WeeklyGoalProgress, target: Money): List<GoalWeekRecord> =
        (1..HISTORY_WEEKS).map { back ->
            val (week, year) = shiftWeekNumberAndYear(progress.weekNumber, progress.year, -back)
            val gross = Money.fromDollars(ClosedWeekGross.dollars(loads, week, year))
            GoalWeekRecord(
                weekNumber = week,
                year = year,
                label = getWeekRange(week, year).third,
                gross = gross,
                met = target.isPositive() && gross >= target,
            )
        }

    fun onFixedCostsInputChange(value: String) {
        _uiState.update { it.copy(fixedCostsInput = WeeklyGoalInputValidator.sanitize(value)) }
    }

    fun applySuggestedGoal(amount: Double) {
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
        if (amount <= 0.0 || _uiState.value.isSavingGoal) return
        persistGoal(amount)
    }

    fun saveGoal() {
        val parsed = WeeklyGoalInputValidator.parseGoalAmount(_uiState.value.goalInput)
        if (parsed == null) {
            _uiState.update { it.copy(goalError = appContext.getString(com.truckerload.R.string.goal_error_enter_amount)) }
            return
        }
        persistGoal(parsed)
    }

    private fun persistGoal(parsed: Double) {
        if (_uiState.value.isEditingGoal) {
            planPrefs.setFixedCosts(WeeklyGoalInputValidator.parseGoalAmount(_uiState.value.fixedCostsInput) ?: 0.0)
        }
        _uiState.update { it.copy(isSavingGoal = true, goalError = null) }
        viewModelScope.launch {
            goalStore.save(parsed).fold(
                onSuccess = {
                    WidgetDataUpdater.updateWidgetData(appContext)
                    _uiState.update {
                        it.copy(isSavingGoal = false, isEditingGoal = false, goalError = null)
                    }
                },
                onFailure = { e ->
                    _uiState.update {
                        it.copy(isSavingGoal = false, goalError = e.message)
                    }
                },
            )
        }
    }

    private data class GoalFeed(
        val progress: WeeklyGoalProgress? = null,
        val closedWeekGross: Double = 0.0,
        val dayPlan: List<DayPlanRow> = emptyList(),
        val weekDiesel: Money = Money.ZERO,
        val tools: GoalPlanToolsUi = GoalPlanToolsUi(),
    )

    private data class FeedSnapshot(val ready: Boolean, val feed: GoalFeed, val mode: GoalViewMode, val fixed: Double)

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

private const val HISTORY_WEEKS = 6
