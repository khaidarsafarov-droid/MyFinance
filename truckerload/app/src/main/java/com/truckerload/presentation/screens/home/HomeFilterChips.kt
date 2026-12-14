package com.truckerload.presentation.screens.home

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.filter.LoadFilter
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.utils.adaptiveHorizontalPadding

/** The one filter row: chips in the shared order, then the calendar button. */
@Composable
@Suppress("LongParameterList", "LongMethod")
internal fun HomeFilterChips(
    uiState: HomeUiState,
    onFilterSelected: (LoadFilter) -> Unit,
    onSelectAllLoads: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenMonthPicker: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tc = LocalTruckColors.current
    val filter = uiState.filter
    val custom = filter == LoadFilter.CALENDAR_DATE || filter == LoadFilter.CALENDAR_WEEK ||
        filter == LoadFilter.DATE_RANGE
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = adaptiveHorizontalPadding()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Chip(stringResource(R.string.home_filter_this_week), filter == LoadFilter.THIS_WEEK) {
                onFilterSelected(LoadFilter.THIS_WEEK)
            }
            Chip(stringResource(R.string.home_filter_today), filter == LoadFilter.TODAY) {
                onFilterSelected(LoadFilter.TODAY)
            }
            Chip(stringResource(R.string.home_filter_last_week), filter == LoadFilter.LAST_WEEK) {
                onFilterSelected(LoadFilter.LAST_WEEK)
            }
            val monthLabel = uiState.selectedMonthLabel.takeIf { filter == LoadFilter.THIS_MONTH && it.isNotBlank() }
            val monthText = monthLabel ?: stringResource(R.string.home_filter_month)
            Chip(monthText, filter == LoadFilter.THIS_MONTH, onOpenMonthPicker)
            val allLabel = uiState.selectedYear?.takeIf { filter == LoadFilter.ALL }?.let {
                stringResource(R.string.home_year_format, it)
            }
            Chip(allLabel ?: stringResource(R.string.home_filter_all_loads), filter == LoadFilter.ALL, onSelectAllLoads)
            Chip(stringResource(R.string.home_filter_dispute), filter == LoadFilter.DISPUTE) {
                onFilterSelected(LoadFilter.DISPUTE)
            }
            Chip(stringResource(R.string.home_filter_not_delivered), filter == LoadFilter.NOT_DELIVERED) {
                onFilterSelected(LoadFilter.NOT_DELIVERED)
            }
            if (custom) {
                val label = if (filter == LoadFilter.CALENDAR_DATE) {
                    uiState.selectedDateLabel
                } else {
                    uiState.selectedWeekLabel
                }
                FilterChip(
                    selected = true,
                    onClick = { onFilterSelected(LoadFilter.THIS_WEEK) },
                    label = {
                        Text(label.ifBlank { stringResource(R.string.home_filter_calendar) })
                    },
                    trailingIcon = {
                        Icon(AppIcons.Close, contentDescription = stringResource(R.string.home_filter_clear_custom))
                    },
                    colors = chipColors(),
                    modifier = Modifier.heightIn(min = 40.dp),
                )
            }
        }
        IconButton(onClick = onOpenCalendar) {
            Icon(
                AppIcons.CalendarMonth,
                contentDescription = stringResource(R.string.home_filter_calendar),
                tint = tc.AccentPrimary,
            )
        }
    }
}

@Composable
private fun chipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = LocalTruckColors.current.AccentPrimary,
    selectedLabelColor = LocalTruckColors.current.OnAccent,
    selectedTrailingIconColor = LocalTruckColors.current.OnAccent,
)

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        colors = chipColors(),
        modifier = Modifier.heightIn(min = 40.dp),
    )
}
