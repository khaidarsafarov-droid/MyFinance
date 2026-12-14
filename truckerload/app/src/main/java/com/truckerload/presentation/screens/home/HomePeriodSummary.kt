package com.truckerload.presentation.screens.home

import android.app.Application
import com.truckerload.R
import com.truckerload.domain.filter.LoadFilter
import com.truckerload.domain.filter.LoadFilterUseCase
import java.util.Calendar

/** Builds the period totals header shown above the Home filter. */
@Suppress("CyclomaticComplexMethod")
internal fun buildPeriodSummaryHeader(
    state: HomeUiState,
    totals: LoadFilterUseCase.Totals,
    app: Application,
): HomeListItem.FilteredSectionHeader? {
    val label = when (state.filter) {
        LoadFilter.CALENDAR_DATE -> if (state.selectedDateLabel.isNotBlank()) {
            state.selectedDateLabel
        } else {
            null
        }

        LoadFilter.CALENDAR_WEEK -> if (state.selectedWeekLabel.isNotBlank()) {
            state.selectedWeekLabel
        } else {
            null
        }

        LoadFilter.YESTERDAY -> app.getString(R.string.home_filter_yesterday)

        LoadFilter.THIS_WEEK -> app.getString(R.string.home_filter_this_week)

        LoadFilter.LAST_WEEK -> app.getString(R.string.home_filter_last_week)

        LoadFilter.THIS_MONTH -> thisMonthLabel(state, app)

        LoadFilter.DISPUTE -> app.getString(R.string.home_filter_dispute)

        LoadFilter.TODAY -> app.getString(R.string.home_filter_today)

        LoadFilter.NOT_DELIVERED -> app.getString(R.string.home_filter_not_delivered)

        LoadFilter.DATE_RANGE -> state.selectedWeekLabel.ifBlank { app.getString(R.string.home_calendar_tab_range) }

        LoadFilter.ALL -> if (state.selectedYear != null) {
            (state.selectedYear ?: Calendar.getInstance().get(Calendar.YEAR)).toString()
        } else {
            app.getString(R.string.home_summary_all_time)
        }
    }
    return label?.let { HomeListItem.FilteredSectionHeader(it, totals) }
}

private fun thisMonthLabel(state: HomeUiState, app: Application): String {
    val month = state.selectedMonth
    val year = state.selectedMonthYear
    return if (month != null && year != null) {
        formatHomeMonthLabel(month, year)
    } else {
        state.selectedMonthLabel.ifBlank { app.getString(R.string.home_filter_month) }
    }
}
