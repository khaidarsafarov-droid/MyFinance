package com.truckerload.domain.goal

import com.truckerload.domain.model.Load
import com.truckerload.domain.money.Money
import java.time.LocalDate

/** One load's share of one calendar day in the day plan. */
data class DayLoadShare(
    val loadId: String,
    /** "Chicago, IL → Dallas, TX", or the trip id. */
    val title: String,
    val share: Money,
    val loadTotal: Money,
    val isTonu: Boolean,
)

/** One closed week for the history card. */
data class GoalWeekRecord(val weekNumber: Int, val year: Int, val label: String, val gross: Money, val met: Boolean)

/** "What load do I need?" numbers for one rate. */
data class LoadNeed(
    val remaining: Money,
    val workDaysLeft: Int,
    val ratePerMile: Double,
    /** Loaded miles that close the week at [ratePerMile], rounded up to 10. */
    val milesOneLoad: Int,
    /** Gross per load when the rest is split over two loads. */
    val perLoadIfTwo: Money,
)

object GoalPlanTools {
    private const val MILES_ROUNDING = 10
    private const val CENTS_PER_DOLLAR = 100.0

    /** Fallback when the week has no miles yet. */
    const val DEFAULT_RATE_PER_MILE = 2.50

    /** Loads (and TONU) that put money on each date of the week, largest share first. */
    fun sharesByDate(loads: List<Load>, from: LocalDate, to: LocalDate): Map<LocalDate, List<DayLoadShare>> {
        val out = LinkedHashMap<LocalDate, MutableList<DayLoadShare>>()
        loads.forEach { load ->
            WeeklyDayAllocation.centsByDate(load).forEach { (date, cents) ->
                if (date.isBefore(from) || date.isAfter(to) || cents == 0L) return@forEach
                out.getOrPut(date) { mutableListOf() }.add(
                    DayLoadShare(
                        loadId = load.id,
                        title = loadTitle(load),
                        share = Money.fromCents(cents),
                        loadTotal = load.totalRate,
                        isTonu = load.isCancelled,
                    ),
                )
            }
        }
        return out.mapValues { (_, list) -> list.sortedByDescending { it.share.cents } }
    }

    fun loadTitle(load: Load): String {
        val from = load.firstPuCityState.ifBlank { load.pointA }.trim()
        val to = load.lastDelCityState.ifBlank { load.pointB }.trim()
        return when {
            from.isNotEmpty() && to.isNotEmpty() -> "$from → $to"
            else -> from.ifEmpty { to }.ifEmpty { load.tripId }
        }
    }

    fun loadNeed(remaining: Money, workDaysLeft: Int, ratePerMile: Double): LoadNeed? {
        if (!remaining.isPositive() || ratePerMile <= 0.0) return null
        val raw = remaining.cents / CENTS_PER_DOLLAR / ratePerMile
        val miles = (kotlin.math.ceil(raw / MILES_ROUNDING) * MILES_ROUNDING).toInt()
        return LoadNeed(
            remaining = remaining,
            workDaysLeft = workDaysLeft,
            ratePerMile = ratePerMile,
            milesOneLoad = miles,
            perLoadIfTwo = remaining.dividedBy(2),
        )
    }

    /** Whether a broker offer closes the week, and what is left after it. */
    fun leftAfterOffer(remaining: Money, offer: Money): Money = (remaining - offer).coerceAtLeast(Money.ZERO)

    /** Consecutive met weeks, newest first, stopping at the first miss. */
    fun streak(history: List<GoalWeekRecord>): Int = history.takeWhile { it.met }.size

    /** Percent change of [current] against [previous]; null without a previous week. */
    fun changePercent(current: Money, previous: Money): Int? {
        if (!previous.isPositive()) return null
        val diff = (current.cents - previous.cents).toDouble() / previous.cents * CENTS_PER_DOLLAR
        return kotlin.math.round(diff).toInt()
    }
}
