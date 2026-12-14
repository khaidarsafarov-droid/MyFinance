package com.truckerload.presentation.screens.home

import com.truckerload.domain.filter.LoadFilter
import com.truckerload.domain.model.Load
import com.truckerload.domain.money.sum
import com.truckerload.domain.week.WeekStartDay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One reporting week of loads with its totals, used for the week section header. */
@Suppress("MaxLineLength")
data class WeekGroup(val weekStart: String, val weekEnd: String, val loadCount: Int, val totalMiles: Double, val totalRate: Double)

/**
 * Week grouping for This month, All loads and custom calendar weeks/dates.
 * Loads without a parsable date are kept in a trailing group with an empty start.
 */
@Suppress("MagicNumber", "MaxLineLength")
object HomeWeekGrouping {
    fun appliesTo(filter: LoadFilter): Boolean = when (filter) {
        LoadFilter.THIS_MONTH,
        LoadFilter.ALL,
        LoadFilter.CALENDAR_WEEK,
        LoadFilter.CALENDAR_DATE,
        LoadFilter.DATE_RANGE,
        -> true

        else -> false
    }

    /** Start of the reporting week that contains [date]. */
    fun weekStartOf(date: LocalDate, weekStart: WeekStartDay): LocalDate {
        val diff = (date.dayOfWeek.value - weekStart.javaDayOfWeek.value + 7) % 7
        return date.minusDays(diff.toLong())
    }

    fun group(loads: List<Load>, weekStart: WeekStartDay): List<HomeListItem> {
        if (loads.isEmpty()) return emptyList()
        val unique = dedupeByTripId(loads)
        val sorted = unique.sortedWith(compareByDescending<Load> { it.date }.thenByDescending { it.parsedAt })
        val buckets = LinkedHashMap<LocalDate?, MutableList<Load>>()
        for (load in sorted) {
            val date = runCatching { LocalDate.parse(load.date.take(10)) }.getOrNull()
            val key = date?.let { weekStartOf(it, weekStart) }
            buckets.getOrPut(key) { mutableListOf() }.add(load)
        }
        val result = mutableListOf<HomeListItem>()
        for ((start, weekLoads) in buckets) {
            val group = WeekGroup(
                weekStart = start?.toString().orEmpty(),
                weekEnd = start?.plusDays(6)?.toString().orEmpty(),
                loadCount = weekLoads.size,
                totalMiles = weekLoads.sumOf { it.drivenMiles },
                totalRate = weekLoads.map { it.totalRate }.sum().cents / 100.0,
            )
            result.add(HomeListItem.WeekHeader(group))
            weekLoads.forEach { result.add(HomeListItem.LoadItem(it)) }
        }
        return result
    }

    /** "Dec 4 - Dec 10" with capitalized month names, independent of the device locale casing. */
    fun rangeLabel(weekStart: String, weekEnd: String, locale: Locale = Locale.getDefault()): String {
        val start = runCatching { LocalDate.parse(weekStart) }.getOrNull() ?: return ""
        val end = runCatching { LocalDate.parse(weekEnd) }.getOrNull() ?: start.plusDays(6)
        val fmt = DateTimeFormatter.ofPattern("MMM d", locale)
        return capitalize(start.format(fmt), locale) + " - " + capitalize(end.format(fmt), locale)
    }

    private fun capitalize(text: String, locale: Locale): String =
        text.replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
}
