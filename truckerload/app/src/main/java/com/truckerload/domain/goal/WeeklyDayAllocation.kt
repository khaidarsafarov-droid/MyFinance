package com.truckerload.domain.goal

import com.truckerload.domain.model.Load
import com.truckerload.domain.model.effectiveFinishDate
import com.truckerload.utils.getPickUpDate
import java.time.LocalDate

/**
 * Splits a load's gross evenly across calendar days from pickup through
 * [com.truckerload.domain.model.Load.effectiveFinishDate].
 *
 * Used by the weekly-goal day plan. Header and widget still attribute a
 * load to [com.truckerload.utils.getLoadReportingWeek].
 */
object WeeklyDayAllocation {

    /** Same cap as [com.truckerload.utils.getLoadDateRange]. */
    const val MAX_LOAD_RANGE_DAYS = 62
    private const val ISO_DATE_LENGTH = 10

    /**
     * Inclusive calendar days the load is active.
     * Cancelled (TONU) loads occupy only the pickup day.
     * Missing pickup date yields an empty list.
     */
    fun loadActiveDates(load: Load): List<LocalDate> {
        val start = isoDate(getPickUpDate(load) ?: load.date) ?: return emptyList()
        val last = if (load.isCancelled) {
            start
        } else {
            val rawEnd = isoDate(load.effectiveFinishDate()) ?: start
            minOf(maxOf(start, rawEnd), start.plusDays(MAX_LOAD_RANGE_DAYS.toLong() - 1L))
        }
        val days = ArrayList<LocalDate>(MAX_LOAD_RANGE_DAYS)
        var day = start
        while (!day.isAfter(last)) {
            days.add(day)
            day = day.plusDays(1)
        }
        return days
    }

    /** One load's cents by date. The shares always sum to [Load.totalRate]. */
    fun centsByDate(load: Load): Map<LocalDate, Long> {
        val days = loadActiveDates(load)
        if (days.isEmpty()) return emptyMap()
        return splitCents(load.totalRate.cents, days)
    }

    /** Overlapping loads add their shares on the same calendar day. */
    fun centsByDate(loads: List<Load>): Map<LocalDate, Long> {
        if (loads.isEmpty()) return emptyMap()
        val totals = LinkedHashMap<LocalDate, Long>()
        loads.forEach { load ->
            centsByDate(load).forEach { (date, cents) ->
                totals[date] = (totals[date] ?: 0L) + cents
            }
        }
        return totals
    }

    fun centsByDateInRange(loads: List<Load>, from: LocalDate, to: LocalDate): Map<LocalDate, Long> =
        centsByDate(loads).filterKeys { date ->
            !date.isBefore(from) && !date.isAfter(to)
        }

    fun centsInRange(loads: List<Load>, from: LocalDate, to: LocalDate): Long {
        val byDate = centsByDateInRange(loads, from, to)
        return byDate.values.sum()
    }

    /**
     * First [remainder] days get one extra cent so the shares sum exactly
     * to [totalCents]. An empty day list yields an empty map.
     */
    fun splitCents(totalCents: Long, days: List<LocalDate>): Map<LocalDate, Long> {
        if (days.isEmpty()) return emptyMap()
        val count = days.size
        val base = totalCents / count
        val remainder = totalCents % count
        return days.mapIndexed { index, date ->
            date to if (index < remainder) base + 1L else base
        }.toMap()
    }

    private fun isoDate(raw: String?): LocalDate? {
        val text = raw?.trim()?.take(ISO_DATE_LENGTH)
            ?.takeIf { it.length == ISO_DATE_LENGTH } ?: return null
        return runCatching { LocalDate.parse(text) }.getOrNull()
    }
}
