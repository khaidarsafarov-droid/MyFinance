@file:Suppress("MagicNumber") // Calendar dates are the data itself.

package com.truckerload.domain.tax

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** Next estimated-tax due date (Form 1040-ES), counted in calendar days; due day itself = 0. */
data class QuarterlyDeadline(val taxYear: Int, val quarter: Int, val date: LocalDate, val daysUntil: Int)

/**
 * 1040-ES due dates, same rule on iOS: Q1 Apr 15, Q2 Jun 15, Q3 Sep 15, Q4 Jan 15 of the next
 * year. A date on a weekend or a federal holiday (MLK Day, DC Emancipation Day observed,
 * Juneteenth observed, Labor Day) moves to the next business day. Pure LocalDate math.
 */
object QuarterlyTaxDates {

    fun nominal(taxYear: Int, quarter: Int): LocalDate = when (quarter) {
        1 -> LocalDate.of(taxYear, 4, 15)
        2 -> LocalDate.of(taxYear, 6, 15)
        3 -> LocalDate.of(taxYear, 9, 15)
        4 -> LocalDate.of(taxYear + 1, 1, 15)
        else -> throw IllegalArgumentException("quarter $quarter")
    }

    fun dueDate(taxYear: Int, quarter: Int): LocalDate = businessDayOnOrAfter(nominal(taxYear, quarter))

    fun next(today: LocalDate): QuarterlyDeadline {
        val (taxYear, quarter, due) = listOf(today.year - 1, today.year)
            .flatMap { y -> (1..4).map { q -> Triple(y, q, dueDate(y, q)) } }
            .sortedBy { it.third }
            .first { !it.third.isBefore(today) }
        return QuarterlyDeadline(taxYear, quarter, due, ChronoUnit.DAYS.between(today, due).toInt())
    }

    fun businessDayOnOrAfter(date: LocalDate): LocalDate {
        var d = date
        while (d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY || isFederalHoliday(d)) {
            d = d.plusDays(1)
        }
        return d
    }

    private fun observed(d: LocalDate): LocalDate = when (d.dayOfWeek) {
        DayOfWeek.SATURDAY -> d.minusDays(1)
        DayOfWeek.SUNDAY -> d.plusDays(1)
        else -> d
    }

    fun isFederalHoliday(d: LocalDate): Boolean {
        val y = d.year
        val mlk = LocalDate.of(y, 1, 1).with(TemporalAdjusters.dayOfWeekInMonth(3, DayOfWeek.MONDAY))
        val labor = LocalDate.of(y, 9, 1).with(TemporalAdjusters.firstInMonth(DayOfWeek.MONDAY))
        return d == mlk || d == labor || d == observed(LocalDate.of(y, 4, 16)) || d == observed(LocalDate.of(y, 6, 19))
    }
}
