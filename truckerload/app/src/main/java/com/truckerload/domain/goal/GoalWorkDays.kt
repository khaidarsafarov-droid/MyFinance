package com.truckerload.domain.goal

import com.truckerload.domain.money.Money
import java.time.LocalDate

/**
 * Work-day aware header numbers (Gemini Goal review, P2: HOS / 34h reset).
 * Days the driver marks off do not count toward the schedule or the
 * needed-per-day amount.
 */
object GoalWorkDays {
    private const val WEEK_DAYS = 7

    fun weekDates(weekStart: LocalDate): List<LocalDate> = (0 until WEEK_DAYS).map { weekStart.plusDays(it.toLong()) }

    fun workDays(start: LocalDate, off: Set<LocalDate>): Int = weekDates(start).count { it !in off }.coerceAtLeast(1)

    /** Work days from today through the week end (today included). */
    fun workDaysLeft(weekStart: LocalDate, today: LocalDate, offDates: Set<LocalDate>): Int =
        weekDates(weekStart).count { !it.isBefore(today) && it !in offDates }

    /**
     * Same progress with schedule and needed-per-day on work days only.
     * Unchanged when nothing is marked off, so the default math stays as before.
     */
    fun adjust(p: WeeklyGoalProgress, start: LocalDate, today: LocalDate, off: Set<LocalDate>): WeeklyGoalProgress {
        val progress = p
        val inWeek = off.filter { it in weekDates(start) }.toSet()
        if (inWeek.isEmpty() || !progress.targetAmount.isPositive()) return progress
        val total = workDays(start, inWeek)
        val elapsed = weekDates(start).count { !it.isAfter(today) && it !in inWeek }
        val left = workDaysLeft(start, today, inWeek)
        val expected = Money.fromCents(progress.targetAmount.cents * elapsed / total)
        val needed = if (progress.dailyTargetNeeded.isPositive()) {
            progress.remainingAmount.dividedBy(left.coerceAtLeast(1))
        } else {
            progress.dailyTargetNeeded
        }
        return progress.copy(
            daysRemainingInWeek = left,
            expectedGrossByNow = expected,
            dailyTargetNeeded = needed,
        )
    }
}
