@file:Suppress(
    "ktlint",
    "MagicNumber",
    "ReturnCount",
    "MaxLineLength",
    "CyclomaticComplexMethod",
)

package com.truckerload.domain.parser

import java.time.DateTimeException
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

/**
 * Strict calendar dates. Invalid days (Feb 30, Apr 31, month 25) are rejected.
 * Feb 29 is accepted only on a leap year. Formatting is always [Locale.US] ASCII.
 *
 * Slash dates default to US month/day. A day above 12, or [preferDayFirst], flips
 * that pair. Dotted dates with both parts ≤ 12 stay day/month (`05.07.2026` = 5 July);
 * a dotted month above 12 is a US date whose slashes OCR read as dots (`07.21.2026` = 21 July).
 */
object CalendarDates {
    const val MIN_YEAR = 1990
    const val MAX_YEAR = 2100

    fun isoOrNull(year: Int, month: Int, day: Int): String? {
        if (year !in MIN_YEAR..MAX_YEAR || month !in 1..12 || day !in 1..31) return null
        val date = try {
            LocalDate.of(year, month, day)
        } catch (_: DateTimeException) {
            null
        } ?: return null
        return String.format(Locale.US, "%04d-%02d-%02d", date.year, date.monthValue, date.dayOfMonth)
    }

    fun isValid(year: Int, month: Int, day: Int): Boolean = isoOrNull(year, month, day) != null

    /**
     * Year for a month/day with no year. Picks the candidate closest to [anchor]
     * inside a forward booking window. Feb 29 searches the nearest leap year
     * instead of rolling onto Feb 28.
     */
    fun resolveYear(month: Int, day: Int, anchor: LocalDate, maxFutureDays: Long = 90): LocalDate? {
        if (month !in 1..12 || day !in 1..31) return null
        val years = if (month == 2 && day == 29) {
            (anchor.year - 1..anchor.year + 4).filter { isLeap(it) }
        } else {
            (anchor.year - 1..anchor.year + 1).toList()
        }
        val candidates = years.mapNotNull { year ->
            try {
                LocalDate.of(year, month, day)
            } catch (_: DateTimeException) {
                null
            }
        }
        if (candidates.isEmpty()) return null
        val preferred = candidates.filter { ChronoUnit.DAYS.between(anchor, it) <= maxFutureDays }
        val pool = preferred.ifEmpty { candidates }
        return pool.minByOrNull { abs(ChronoUnit.DAYS.between(anchor, it)) }
    }

    /**
     * Walks stops in order. A yearless January that lands more than 180 days
     * before the previous stop moves forward one year (Dec 31 → Jan 2).
     */
    fun resolveStopSequence(
        raw: List<StopDateParts>,
        anchor: LocalDate,
    ): List<LocalDate?> {
        var cursor = anchor
        return raw.map { part ->
            val resolved = if (part.explicitYear != null) {
                try {
                    LocalDate.of(part.explicitYear, part.month, part.day)
                } catch (_: DateTimeException) {
                    null
                }
            } else {
                var candidate = resolveYear(part.month, part.day, cursor)
                if (candidate != null && ChronoUnit.DAYS.between(cursor, candidate) < -180) {
                    candidate = try {
                        LocalDate.of(candidate.year + 1, part.month, part.day)
                    } catch (_: DateTimeException) {
                        null
                    } ?: candidate
                }
                candidate
            }
            if (resolved != null) cursor = resolved
            resolved
        }
    }

    private fun isLeap(year: Int): Boolean = try {
        LocalDate.of(year, 2, 29)
        true
    } catch (_: DateTimeException) {
        false
    }
}

data class StopDateParts(
    val explicitYear: Int?,
    val month: Int,
    val day: Int,
)
