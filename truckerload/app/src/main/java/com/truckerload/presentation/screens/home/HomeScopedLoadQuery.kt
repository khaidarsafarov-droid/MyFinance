package com.truckerload.presentation.screens.home

import com.truckerload.data.repository.LoadRepository
import com.truckerload.domain.filter.LoadFilter
import com.truckerload.domain.model.Load
import com.truckerload.utils.getMonthRange
import com.truckerload.utils.getYesterdayDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import java.util.Calendar

/**
 * Room subscription for Home filters that still hydrate in memory
 * (day / month). Week / ALL / dispute lists use paging instead.
 *
 * Day and month queries overlap the denormalized PU–DEL span so a trip
 * that started yesterday still appears on today's calendar day.
 */
@Suppress("LongParameterList", "CyclomaticComplexMethod", "MagicNumber")
internal object HomeScopedLoadQuery {
    fun observe(
        filter: LoadFilter,
        selectedDate: String?,
        selectedMonthYear: Int?,
        selectedMonth: Int?,
        loadRepository: LoadRepository,
        selectedWeekStart: String? = null,
        selectedWeekEnd: String? = null,
    ): Flow<List<Load>> = when (filter) {
        LoadFilter.THIS_WEEK,
        LoadFilter.LAST_WEEK,
        LoadFilter.DISPUTE,
        -> flowOf(emptyList())

        LoadFilter.ALL -> loadRepository.watchLoads()

        LoadFilter.CALENDAR_WEEK -> {
            val start = selectedWeekStart
            val end = start?.let {
                runCatching { java.time.LocalDate.parse(it).plusDays(6).toString() }.getOrNull()
            }
            if (start.isNullOrBlank() || end == null) {
                flowOf(emptyList())
            } else {
                loadRepository.getLoadsOverlappingRange(start, end)
            }
        }

        LoadFilter.DATE_RANGE -> {
            val start = selectedWeekStart
            val end = selectedWeekEnd ?: start
            if (start.isNullOrBlank() || end.isNullOrBlank()) {
                flowOf(emptyList())
            } else {
                loadRepository.getLoadsOverlappingRange(start, end)
            }
        }

        LoadFilter.THIS_MONTH -> {
            val cal = Calendar.getInstance()
            val year = selectedMonthYear ?: cal.get(Calendar.YEAR)
            val month = selectedMonth ?: (cal.get(Calendar.MONTH) + 1)
            val (start, end) = getMonthRange(month, year)
            loadRepository.getLoadsOverlappingRange(start, end)
        }

        LoadFilter.YESTERDAY ->
            loadRepository.getLoadsOverlappingDay(getYesterdayDate())

        LoadFilter.TODAY -> loadRepository.getLoadsOverlappingDay(todayIso())

        LoadFilter.NOT_DELIVERED -> loadRepository.watchLoads()

        LoadFilter.CALENDAR_DATE -> {
            val date = selectedDate
            if (date.isNullOrBlank()) {
                flowOf(emptyList())
            } else {
                loadRepository.getLoadsOverlappingDay(date)
            }
        }
    }
}

private fun todayIso(): String {
    val cal = Calendar.getInstance()
    return "%04d-%02d-%02d".format(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
}
