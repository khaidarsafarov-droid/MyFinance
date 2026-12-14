package com.truckerload.domain.filter

import com.truckerload.domain.model.Load
import com.truckerload.domain.money.Money
import com.truckerload.utils.getCurrentWeekNumberAndYear
import com.truckerload.utils.getLoadDateRange
import com.truckerload.utils.getPreviousWeekNumberAndYear
import com.truckerload.utils.getWeekNumberAndYearFromDate
import com.truckerload.utils.getYesterdayDate
import com.truckerload.utils.isLoadInWeek
import com.truckerload.utils.parseDateFromQuery
import java.util.Calendar
import java.util.Locale

/** Фильтрация и агрегация грузов — чистая domain-логика без UI-зависимостей. */
class LoadFilterUseCase {

    fun filterLoads(
        loads: List<Load>,
        filter: LoadFilter,
        searchQuery: String,
        selectedDate: String?,
        selectedWeekStart: String?,
        selectedWeekEnd: String?,
        selectedYear: Int?,
        selectedMonthYear: Int? = null,
        selectedMonth: Int? = null,
        dateIndex: Map<String, List<Load>>? = null,
    ): List<Load> {
        var list = loads

        if (searchQuery.isNotBlank()) {
            val q = searchQuery.trim()
            val parsedDate = parseDateFromQuery(q)
            list = if (parsedDate != null) {
                list.filter { parsedDate in getLoadDateRange(it) }
            } else {
                val qLower = q.lowercase()
                list.filter {
                    it.tripId.lowercase().contains(qLower) ||
                        it.pointA.lowercase().contains(qLower) ||
                        it.pointB.lowercase().contains(qLower) ||
                        it.date.contains(q)
                }
            }
        }

        list = when (filter) {
            LoadFilter.ALL -> {
                if (selectedYear != null) {
                    list.filter { it.date.length >= 4 && it.date.substring(0, 4).toIntOrNull() == selectedYear }
                } else {
                    list
                }
            }
            LoadFilter.YESTERDAY -> list.filter { getYesterdayDate() in getLoadDateRange(it) }
            LoadFilter.TODAY -> list.filter { todayDate() in getLoadDateRange(it) }

            // Not cancelled and not marked delivered (no actual finish date).
            LoadFilter.NOT_DELIVERED -> list.filter { !it.isCancelled && it.actualFinishDate.isNullOrBlank() }

            LoadFilter.THIS_WEEK -> {
                val (week, year) = getCurrentWeekNumberAndYear()
                list.filter { isLoadInWeek(it, week, year) }
            }

            LoadFilter.LAST_WEEK -> {
                val (week, year) = getPreviousWeekNumberAndYear()
                list.filter { isLoadInWeek(it, week, year) }
            }

            LoadFilter.THIS_MONTH -> {
                val cal = Calendar.getInstance()
                val year = selectedMonthYear ?: cal.get(Calendar.YEAR)
                val month = selectedMonth ?: (cal.get(Calendar.MONTH) + 1)
                val prefix = "%04d-%02d".format(year, month)
                list.filter { load -> getLoadDateRange(load).any { it.startsWith(prefix) } }
            }

            LoadFilter.CALENDAR_WEEK -> {
                if (selectedWeekStart != null) {
                    val (week, year) = getWeekNumberAndYearFromDate(selectedWeekStart)
                    list.filter { isLoadInWeek(it, week, year) }
                } else {
                    list
                }
            }

            LoadFilter.DATE_RANGE -> {
                val start = selectedWeekStart
                val end = selectedWeekEnd ?: start
                if (start != null && end != null) {
                    list.filter { load -> getLoadDateRange(load).any { it in start..end } }
                } else {
                    list
                }
            }

            LoadFilter.CALENDAR_DATE -> {
                if (selectedDate != null) {
                    list.filter { load -> selectedDate in getLoadDateRange(load) }
                } else {
                    list
                }
            }

            // Active and completed: a load that was disputed stays findable forever.
            LoadFilter.DISPUTE -> list.filter { it.isDispute && !it.disputeCompleted }
        }

        return list.sortedWith(compareByDescending<Load> { it.date }.thenByDescending { it.parsedAt })
    }

    data class Totals(val loadCount: Int, val totalRate: Money, val totalMiles: Double, val avgRpm: Double = 0.0) {
        val avgRpmFormatted: String
            get() = if (totalMiles > 0) {
                val perMile = totalRate.cents / 100.0 / totalMiles
                if (com.truckerload.domain.units.DisplayUnits.isMetric) {
                    "$${String.format(
                        Locale.US,
                        "%.2f",
                        com.truckerload.domain.units.MeasurementUnits.displayRatePerDistance(perMile),
                    )} / km"
                } else {
                    "$${String.format(Locale.US, "%.2f", perMile)} / mi"
                }
            } else {
                "—"
            }
    }

    fun calculateTotals(loads: List<Load>): Totals {
        val totalRate = loads.fold(Money.ZERO) { acc, load -> acc + load.totalRate }
        val totalMiles = loads.sumOf { it.drivenMiles }
        return Totals(
            loadCount = loads.size,
            totalRate = totalRate,
            totalMiles = totalMiles,
            avgRpm = if (totalMiles > 0) totalRate.cents / 100.0 / totalMiles else 0.0,
        )
    }
}

private fun todayDate(): String {
    val cal = Calendar.getInstance()
    return "%04d-%02d-%02d".format(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
}
