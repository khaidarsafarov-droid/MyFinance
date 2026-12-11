package com.truckerload.presentation.screens.goal

import com.truckerload.domain.goal.ClosedWeekGross
import com.truckerload.domain.goal.DayPlanRow
import com.truckerload.domain.goal.GoalPlanTools
import com.truckerload.domain.goal.GoalWeekRecord
import com.truckerload.domain.goal.GoalWeekSelection
import com.truckerload.domain.goal.GoalWorkDays
import com.truckerload.domain.goal.WeekYieldSnapshot
import com.truckerload.domain.goal.WeeklyDayAllocation
import com.truckerload.domain.goal.WeeklyDayPlan
import com.truckerload.domain.goal.WeeklyGoalCalculator
import com.truckerload.domain.goal.WeeklyGoalProgress
import com.truckerload.domain.model.Diesel
import com.truckerload.domain.model.Load
import com.truckerload.domain.money.Money
import com.truckerload.utils.AppTime
import com.truckerload.utils.getCurrentWeekNumberAndYear
import com.truckerload.utils.getPreviousWeekNumberAndYear
import com.truckerload.utils.getWeekNumberAndYearFromTimestamp
import com.truckerload.utils.getWeekRange
import com.truckerload.utils.isLoadInWeek
import com.truckerload.utils.shiftWeekNumberAndYear
import java.time.LocalDate

/** Previous / next week, plus "back to this week" when a closed week is on screen. */
internal data class GoalWeekPaging(
    val viewingCurrentWeek: Boolean = true,
    val onPreviousWeek: () -> Unit = {},
    val onNextWeek: () -> Unit = {},
    val onBackToCurrentWeek: () -> Unit = {},
)

/** Inputs for one recompute of the goal screen. The clock is [com.truckerload.utils.AppTime]. */
internal data class GoalWeekInputs(
    val loads: List<Load>,
    val goal: Double,
    val sqlYield: WeekYieldSnapshot,
    /** Null follows the current reporting week. */
    val selectedWeek: Pair<Int, Int>?,
    val diesel: List<Diesel> = emptyList(),
    val offDays: Set<LocalDate> = emptySet(),
)

internal data class GoalFeed(
    val progress: WeeklyGoalProgress? = null,
    val closedWeekGross: Double = 0.0,
    val dayPlan: List<DayPlanRow> = emptyList(),
    val weekDiesel: Money = Money.ZERO,
    val tools: GoalPlanToolsUi = GoalPlanToolsUi(),
    /** False on a closed week: the screen shows that week's stats and does not edit them. */
    val viewingCurrentWeek: Boolean = true,
)

/**
 * Progress, day plan and history for the week on screen.
 * Gross is that week's loads. A past week does not invent a daily target
 * from a one-day remainder. The current week still adjusts for days off.
 */
internal fun assembleGoalWeek(inputs: GoalWeekInputs): GoalFeed {
    val today = AppTime.localDate()
    val current = getCurrentWeekNumberAndYear()
    val window = GoalWeekSelection.window(inputs.selectedWeek, current)
    val target = Money.fromDollars(inputs.goal)
    val raw = rawProgress(inputs, window.weekNumber, window.year, window.viewingCurrentWeek, target)
    val (start, end, _) = getWeekRange(raw.weekNumber, raw.year)
    val weekStart = LocalDate.parse(start)
    val weekEnd = LocalDate.parse(end)
    val progress = adjusted(raw, window.viewingCurrentWeek, weekStart, today, inputs.offDays)
    val (closedWeek, closedYear) = getPreviousWeekNumberAndYear()
    return GoalFeed(
        progress = progress,
        closedWeekGross = ClosedWeekGross.dollars(inputs.loads, closedWeek, closedYear),
        dayPlan = dayPlan(inputs, weekStart, weekEnd, today, target),
        weekDiesel = weekDiesel(inputs.diesel, progress),
        tools = GoalPlanToolsUi(
            dayLoads = GoalPlanTools.sharesByDate(inputs.loads, weekStart, weekEnd),
            history = weekHistory(inputs.loads, progress, target),
            workDays = GoalWorkDays.workDays(weekStart, inputs.offDays),
        ),
        viewingCurrentWeek = window.viewingCurrentWeek,
    )
}

private fun rawProgress(
    inputs: GoalWeekInputs,
    weekNumber: Int,
    year: Int,
    viewingCurrentWeek: Boolean,
    target: Money,
): WeeklyGoalProgress {
    if (viewingCurrentWeek) {
        return WeeklyGoalCalculator.calculateCurrentWeek(target, inputs.loads, inputs.sqlYield)
    }
    val weekLoads = inputs.loads.filter { isLoadInWeek(it, weekNumber, year) }
    return WeeklyGoalCalculator.calculate(target, weekLoads, weekNumber, year)
}

private fun adjusted(
    raw: WeeklyGoalProgress,
    viewingCurrentWeek: Boolean,
    weekStart: LocalDate,
    today: LocalDate,
    offDays: Set<LocalDate>,
): WeeklyGoalProgress {
    if (!viewingCurrentWeek) return raw
    return GoalWorkDays.adjust(raw, weekStart, today, offDays)
}

@Suppress("MaxLineLength")
private fun dayPlan(inputs: GoalWeekInputs, weekStart: LocalDate, weekEnd: LocalDate, today: LocalDate, target: Money): List<DayPlanRow> =
    WeeklyDayPlan.rows(
        weekStart = weekStart,
        today = today,
        grossCentsByDate = WeeklyDayAllocation.centsByDateInRange(inputs.loads, weekStart, weekEnd),
        dailyPlanNorm = WeeklyDayPlan.dailyNorm(target, GoalWorkDays.workDays(weekStart, inputs.offDays)),
        targetAmount = target,
        offDates = inputs.offDays,
    )

private fun weekDiesel(diesel: List<Diesel>, progress: WeeklyGoalProgress): Money = diesel
    .filter { fill ->
        // Goal weeks follow the loads calendar. A fill stored under the diesel
        // card's own week (often Monday) must still land on the week of its date.
        val (week, year) = getWeekNumberAndYearFromTimestamp(fill.fillMillis)
        week == progress.weekNumber && year == progress.year
    }
    .fold(Money.ZERO) { acc, fill -> acc + fill.totalAmount }

/** Last closed weeks before the week on screen, newest first, judged against the current goal. */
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

private const val HISTORY_WEEKS = 6
