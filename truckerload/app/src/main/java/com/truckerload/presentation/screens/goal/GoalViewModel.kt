package com.truckerload.presentation.screens.goal

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.truckerload.data.preferences.GoalPlanPrefs
import com.truckerload.data.preferences.WeeklyProfitGoalStore
import com.truckerload.data.repository.DieselRepository
import com.truckerload.data.repository.LoadRepository
import com.truckerload.domain.goal.ClosedWeekGross
import com.truckerload.domain.goal.DayPlanRow
import com.truckerload.domain.goal.GoalViewMode
import com.truckerload.domain.goal.WeeklyDayAllocation
import com.truckerload.domain.goal.WeeklyDayPlan
import com.truckerload.domain.goal.WeeklyGoalCalculator
import com.truckerload.domain.goal.WeeklyGoalProgress
import com.truckerload.domain.money.Money
import com.truckerload.domain.ux.UxMotivation
import com.truckerload.domain.week.WeekStartRuntime
import com.truckerload.utils.AppTime
import com.truckerload.utils.getPreviousWeekNumberAndYear
import com.truckerload.utils.getWeekRange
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
        dieselRepository.getAllDiesel(),
    ) { loads, goal, sqlYield, _, diesel ->
        val today = AppTime.localDate()
        val target = Money.fromDollars(goal)
        val progress = WeeklyGoalCalculator.calculateCurrentWeek(target, loads, sqlYield)
        val (start, end, _) = getWeekRange(progress.weekNumber, progress.year)
        val weekStart = LocalDate.parse(start)
        val weekEnd = LocalDate.parse(end)
        val dayPlan = WeeklyDayPlan.rows(
            weekStart = weekStart,
            today = today,
            grossCentsByDate = WeeklyDayAllocation.centsByDateInRange(loads, weekStart, weekEnd),
            dailyPlanNorm = WeeklyDayPlan.dailyNorm(target),
            targetAmount = target,
        )
        val (closedWeek, closedYear) = getPreviousWeekNumberAndYear()
        GoalFeed(
            progress = progress,
            closedWeekGross = ClosedWeekGross.dollars(loads, closedWeek, closedYear),
            dayPlan = dayPlan,
            weekDiesel = diesel
                .filter { it.weekNumber == progress.weekNumber && it.year == progress.year }
                .fold(Money.ZERO) { acc, fill -> acc + fill.totalAmount },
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
                        basis = GoalBasisUi(
                            mode = snap.mode,
                            weekDiesel = feed.weekDiesel,
                            fixedCosts = Money.fromDollars(snap.fixed),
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
)
