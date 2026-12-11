package com.truckerload.domain.model

import java.time.Instant
import java.time.ZoneId

/**
 * Tax year of a diesel fill is the year of its own fill date ([Diesel.businessDate]).
 * The stored [Diesel.year] is the reporting week-year, so a late-December
 * fill can belong to week 1 of the next year and must still deduct this year.
 */
object DieselCalendarYear {
    fun of(addedAtMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Int =
        Instant.ofEpochMilli(addedAtMillis).atZone(zone).year

    /** Fills whose own fill date falls in [year] (no time zone: the date is stored). */
    fun inYear(fills: List<Diesel>, year: Int): List<Diesel> {
        val prefix = "%04d-".format(year)
        return fills.filter { it.businessDate.startsWith(prefix) }
    }
}
