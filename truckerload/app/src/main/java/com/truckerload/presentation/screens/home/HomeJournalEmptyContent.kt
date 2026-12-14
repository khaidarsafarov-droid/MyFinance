package com.truckerload.presentation.screens.home

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.filter.LoadFilter

@Composable
internal fun HomeJournalEmptyContent(
    filter: LoadFilter,
    searchQuery: String,
    onAddLoad: () -> Unit,
    onClearSearch: () -> Unit,
    onResetFilter: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val searching = searchQuery.isNotBlank()
    val nonDefaultFilter = filter != LoadFilter.THIS_WEEK
    if (searching) {
        HomeEmptyJournal(
            title = stringResource(R.string.home_journal_nothing_found),
            body = stringResource(R.string.home_empty_filtered_body),
            ctaLabel = stringResource(R.string.home_search_clear),
            onCta = onClearSearch,
            secondaryLabel = if (nonDefaultFilter) stringResource(R.string.home_reset_filter) else null,
            onSecondary = if (nonDefaultFilter) onResetFilter else null,
            modifier = modifier.padding(horizontal = 16.dp),
        )
        return
    }
    val title = when (filter) {
        LoadFilter.ALL -> stringResource(R.string.home_empty_all_title)
        LoadFilter.CALENDAR_WEEK -> stringResource(R.string.home_empty_calendar_week)
        LoadFilter.CALENDAR_DATE -> stringResource(R.string.home_empty_calendar_date)
        LoadFilter.YESTERDAY -> stringResource(R.string.home_empty_yesterday)
        LoadFilter.THIS_WEEK -> stringResource(R.string.home_empty_this_week)
        LoadFilter.LAST_WEEK -> stringResource(R.string.home_empty_last_week)
        LoadFilter.THIS_MONTH -> stringResource(R.string.home_empty_this_month)
        LoadFilter.DISPUTE -> stringResource(R.string.home_empty_dispute)
        LoadFilter.TODAY -> stringResource(R.string.home_empty_today)
        LoadFilter.NOT_DELIVERED -> stringResource(R.string.home_empty_not_delivered)
        LoadFilter.DATE_RANGE -> stringResource(R.string.home_empty_date_range)
    }
    val body = if (filter == LoadFilter.THIS_WEEK || filter == LoadFilter.ALL) {
        stringResource(R.string.ux_home_empty_reciprocity)
    } else {
        stringResource(R.string.home_empty_filtered_body)
    }
    val ctaLabel = stringResource(
        if (filter == LoadFilter.ALL || filter == LoadFilter.THIS_WEEK) {
            R.string.empty_add_first_load
        } else {
            R.string.home_empty_cta
        },
    )
    HomeEmptyJournal(
        title = title,
        body = body,
        ctaLabel = ctaLabel,
        onCta = onAddLoad,
        secondaryLabel = if (nonDefaultFilter) stringResource(R.string.home_reset_filter) else null,
        onSecondary = if (nonDefaultFilter) onResetFilter else null,
        modifier = modifier.padding(horizontal = 16.dp),
    )
}
