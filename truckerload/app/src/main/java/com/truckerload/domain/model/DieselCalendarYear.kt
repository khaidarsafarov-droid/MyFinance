package com.truckerload.domain.model

import java.time.Instant
import java.time.ZoneId

/**
 * Tax year of a diesel fill is the calendar year of the pump timestamp.
 * The stored [Diesel.year] is the reporting week-year, so a late-December
 * fill can belong to week 1 of the next year and must still deduct this year.
 */
object DieselCalendarYear {
    fun of(addedAtMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Int =
        Instant.ofEpochMilli(addedAtMillis).atZone(zone).year

    fun inYear(
        fills: List<Diesel>,
        year: Int,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<Diesel> = fills.filter { of(it.addedAt, zone) == year }
}
