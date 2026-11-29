package com.truckerload.domain.goal

import com.truckerload.domain.filter.LoadFilterUseCase
import com.truckerload.domain.model.Load
import com.truckerload.domain.money.Money
import com.truckerload.utils.AppTime
import com.truckerload.utils.getCurrentWeekNumberAndYear
import com.truckerload.utils.getDaysActiveForWeek
import com.truckerload.utils.getDaysRemainingForWeek
import com.truckerload.utils.getWeekRange
import com.truckerload.utils.isLoadInWeek
import java.time.LocalDate

object WeeklyGoalCalculator {
    private const val PERCENT_SCALE = 100
    private const val PERCENT_CAP_BELOW_GOAL = 99

    /**
     * Display percent of the weekly goal. Not capped at 100.
     * Zero when [goalCents] is not positive, so a missing goal never divides by zero.
     */
    fun displayPercent(currentCents: Long, goalCents: Long): Float {
        if (goalCents <= 0L) return 0f
        return (currentCents.toFloat() / goalCents.toFloat() * PERCENT_SCALE).coerceAtLeast(0f)
    }

    /**
     * Caption percent: half-up. Stays at most 99 while the goal is not yet
     * reached, so $14,999 / $15,000 never paints as 100%.
     */
    fun displayPercentLabel(currentCents: Long, goalCents: Long): Int {
        if (goalCents <= 0L || currentCents <= 0L) return 0
        val raw = currentCents.toDouble() / goalCents.toDouble() * PERCENT_SCALE
        return displayPercentLabel(raw.toFloat())
    }

    fun displayPercentLabel(rawPercent: Float): Int {
        val rounded = kotlin.math.round(rawPercent).toInt().coerceAtLeast(0)
        return if (rawPercent < PERCENT_SCALE) {
            rounded.coerceAtMost(PERCENT_CAP_BELOW_GOAL)
        } else {
            rounded
        }
    }

    /** Gross per active day (PU → DEL durations, ceil, min 1 day per load). */
    fun calculateDailyPace(weekLoads: List<Load>): Money = LoadYieldCalculator.actualDailyYield(weekLoads)

    fun calculate(
        targetAmount: Money,
        weekLoads: List<Load>,
        weekNumber: Int,
        year: Int,
        sqlYield: WeekYieldSnapshot? = null,
    ): WeeklyGoalProgress {
        val today = AppTime.localDate()
        val totals = LoadFilterUseCase().calculateTotals(weekLoads)
        val loadGross = totals.totalRate
        val sqlGross = sqlYield?.totalGross ?: Money.ZERO
        // Prefer the larger gross: SQL misses weekNumber=0 rows that isLoadInWeek still includes.
        val currentGross = maxOf(sqlGross, loadGross)
        val (weekStartIso, weekEndIso, weekLabel) = getWeekRange(weekNumber, year)

        val (currentWeek, currentYear) = getCurrentWeekNumberAndYear()
        val isCurrentWeek = weekNumber == currentWeek && year == currentYear
        val daysActiveCalendar = getDaysActiveForWeek(weekNumber, year)
        val daysRemaining = getDaysRemainingForWeek(weekNumber, year)
        val weekStartDate = LocalDate.parse(weekStartIso)
        val weekEndDate = LocalDate.parse(weekEndIso)
        val onRoadDays = LoadYieldCalculator.onRoadDays(weekLoads, weekStartDate, weekEndDate, today)
        val totalActiveDays = onRoadDays.toDouble()
        val actualDailyYield = yieldThroughToday(
            weekLoads,
            weekStartDate,
            weekEndDate,
            today,
            onRoadDays,
        )

        // Past weeks do not invent a daily target from a one-day remainder.
        val dailyTargetNeeded = if (isCurrentWeek) {
            GoalMoneyMath.dailyTarget(targetAmount, currentGross, daysRemaining)
        } else {
            Money.ZERO
        }
        val expectedGrossByNow = GoalMoneyMath.expectedGrossByNow(targetAmount, daysActiveCalendar)
        val remaining = (targetAmount - currentGross).coerceAtLeast(Money.ZERO)

        val progressPercent = displayPercent(currentGross.cents, targetAmount.cents)

        val paceStatus = when {
            targetAmount.cents <= 0L -> PaceStatus.BEHIND
            currentGross >= targetAmount -> PaceStatus.GOAL_MET
            !isCurrentWeek -> PaceStatus.BEHIND
            weekLoads.isEmpty() || actualDailyYield.cents <= 0L -> PaceStatus.BEHIND
            actualDailyYield >= dailyTargetNeeded.scaledBy(1.05) -> PaceStatus.AHEAD
            actualDailyYield >= dailyTargetNeeded.scaledBy(0.92) -> PaceStatus.ON_TRACK
            else -> PaceStatus.BEHIND
        }

        return WeeklyGoalProgress(
            targetAmount = targetAmount,
            currentGross = currentGross,
            progressPercent = progressPercent,
            remainingAmount = remaining,
            daysActiveCalendar = daysActiveCalendar,
            daysRemainingInWeek = daysRemaining,
            totalActiveDays = kotlin.math.round(totalActiveDays * 10.0) / 10.0,
            actualDailyYield = actualDailyYield,
            dailyTargetNeeded = dailyTargetNeeded,
            expectedGrossByNow = expectedGrossByNow,
            paceStatus = paceStatus,
            weekLabel = weekLabel,
            weekNumber = weekNumber,
            year = year,
            loadsCount = totals.loadCount,
            totalMiles = totals.totalMiles,
        )
    }

    @Suppress("MaxLineLength")
    fun calculateCurrentWeek(targetAmount: Money, allLoads: List<Load>, sqlYield: WeekYieldSnapshot? = null): WeeklyGoalProgress {
        val (weekNumber, year) = getCurrentWeekNumberAndYear()
        val weekLoads = allLoads.filter { isLoadInWeek(it, weekNumber, year) }
        return calculate(targetAmount, weekLoads, weekNumber, year, sqlYield)
    }

    private fun yieldThroughToday(
        weekLoads: List<Load>,
        weekStart: LocalDate,
        weekEnd: LocalDate,
        today: LocalDate,
        onRoadDays: Int,
    ): Money {
        if (onRoadDays <= 0 || today.isBefore(weekStart)) return Money.ZERO
        val until = if (today.isBefore(weekEnd)) today else weekEnd
        return Money.fromCents(
            WeeklyDayAllocation.centsInRange(weekLoads, weekStart, until),
        ).dividedBy(onRoadDays)
    }
}
