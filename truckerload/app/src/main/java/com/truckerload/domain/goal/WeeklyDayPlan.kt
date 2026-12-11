package com.truckerload.domain.goal

import com.truckerload.domain.money.Money
import java.time.LocalDate

enum class DayPlanStatus {
    PAST_MET,
    PAST_MISSED,
    TODAY,
    FUTURE,
    FUTURE_BOOKED,
}

data class DayPlanRow(
    val date: LocalDate,
    val gross: Money,
    val status: DayPlanStatus,
    /** Rounded actual ÷ daily plan norm, in percent. Zero when no norm is set. */
    val planPercent: Int,
    /** 0..1 for the today ring (and the muted booked-day ring). */
    val planFraction: Float,
    /** Fill-in amount for an empty future day, so the card can sum to the goal. */
    val needed: Money = Money.ZERO,
    /** Marked by the driver as a day off / 34-hour reset: no norm, no minus, no fill-in. */
    val offDay: Boolean = false,
)

/**
 * Seven rows for the reporting week, in week-start order.
 * Gross is keyed by calendar date (even split of each load over PU..finish).
 */
object WeeklyDayPlan {
    /**
     * Stable daily amount (goal ÷ 7, half-up). Percent, the ring, and
     * PAST_MET / PAST_MISSED use this, not the remainder pace.
     * Same name as pack B #16; rounding follows GoalMoneyMath / Money.dividedBy.
     */
    fun dailyNorm(targetAmount: Money): Money = targetAmount.dividedBy(7)

    /** Goal ÷ work days in the week (days not marked off), at least one. */
    fun dailyNorm(targetAmount: Money, workDays: Int): Money = targetAmount.dividedBy(workDays.coerceIn(1, 7))

    @Suppress("LongParameterList") // Pure inputs; a wrapper type would only move the list.
    fun rows(
        weekStart: LocalDate,
        today: LocalDate,
        grossCentsByDate: Map<LocalDate, Long>,
        dailyPlanNorm: Money,
        targetAmount: Money,
        offDates: Set<LocalDate> = emptySet(),
    ): List<DayPlanRow> {
        val dates = (0..6).map { offset -> weekStart.plusDays(offset.toLong()) }
        val grosses = dates.map { date -> Money.fromCents(grossCentsByDate[date] ?: 0L) }
        val weekGross = grosses.fold(Money.ZERO, Money::plus)
        val fill = (targetAmount - weekGross).coerceAtLeast(Money.ZERO)
        val uncovered = dates.mapIndexedNotNull { index, date ->
            index.takeIf { date.isAfter(today) && grosses[index].cents == 0L && date !in offDates }
        }
        val uncoveredDates = uncovered.map { dates[it] }
        val neededByDate = WeeklyDayAllocation.splitCents(fill.cents, uncoveredDates)

        return dates.mapIndexed { index, date ->
            val gross = grosses[index]
            val status = when {
                date.isBefore(today) -> {
                    if (met(gross, dailyPlanNorm)) DayPlanStatus.PAST_MET else DayPlanStatus.PAST_MISSED
                }

                date.isAfter(today) -> {
                    if (gross.cents > 0L) DayPlanStatus.FUTURE_BOOKED else DayPlanStatus.FUTURE
                }

                else -> DayPlanStatus.TODAY
            }
            DayPlanRow(
                date = date,
                gross = gross,
                status = status,
                planPercent = percentOf(gross, dailyPlanNorm),
                planFraction = fractionOf(gross, dailyPlanNorm),
                needed = Money.fromCents(neededByDate[date] ?: 0L),
                offDay = date in offDates,
            )
        }
    }

    fun percentOf(gross: Money, needed: Money): Int {
        if (needed.cents <= 0L) return if (gross.cents > 0L) 100 else 0
        val rounded = (gross.cents * 100L + needed.cents / 2L) / needed.cents
        return rounded.toInt().coerceAtLeast(0)
    }

    private fun met(gross: Money, needed: Money): Boolean {
        if (needed.cents <= 0L) return gross.cents > 0L
        return gross.cents >= needed.cents
    }

    private fun fractionOf(gross: Money, needed: Money): Float = when {
        needed.cents <= 0L -> if (gross.cents > 0L) 1f else 0f
        else -> (gross.cents.toFloat() / needed.cents.toFloat()).coerceIn(0f, 1f)
    }
}
