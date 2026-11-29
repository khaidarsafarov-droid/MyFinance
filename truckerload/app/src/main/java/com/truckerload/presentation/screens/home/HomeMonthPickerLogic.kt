package com.truckerload.presentation.screens.home

import com.truckerload.utils.getWeekRange
import java.time.LocalDate
import java.util.Locale

private const val HISTORY_YEAR_RESERVE = 10

/** Year steppers follow journal history, the initial year, and a 10-year reserve. */
internal fun monthPickerYearBounds(availableYears: List<Int>, todayYear: Int, initialYear: Int): IntRange {
    val historyMin = availableYears.minOrNull() ?: (todayYear - HISTORY_YEAR_RESERVE)
    val historyMax = availableYears.maxOrNull() ?: todayYear
    val start = minOf(historyMin, initialYear, todayYear)
    val end = maxOf(historyMax, initialYear, todayYear)
    return start..end
}

/**
 * Stand-alone names of months a trucking week covers besides [visibleMonth]/[visibleYear],
 * or null when the whole week sits in the visible month.
 */
internal fun weekSpillMonthNames(
    weekNumber: Int,
    weekYear: Int,
    visibleMonth: Int,
    visibleYear: Int,
    locale: Locale = Locale.getDefault(),
): String? {
    val (start, end, _) = getWeekRange(weekNumber, weekYear)
    return adjacentMonthNames(listOf(start, end), visibleMonth, visibleYear, locale)
}

internal fun adjacentMonthNames(isoDates: List<String>, visibleMonth: Int, visibleYear: Int, locale: Locale): String? {
    val extra = isoDates.mapNotNull { date ->
        val parsed = runCatching { LocalDate.parse(date) }.getOrNull() ?: return@mapNotNull null
        if (parsed.monthValue == visibleMonth && parsed.year == visibleYear) {
            null
        } else {
            val name = standaloneMonthName(parsed.monthValue, locale)
            if (parsed.year != visibleYear) "$name ${parsed.year}" else name
        }
    }.distinct()
    return extra.takeIf { it.isNotEmpty() }?.joinToString(", ")
}
