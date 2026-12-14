package com.truckerload.presentation.components

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.filter.LoadFilter
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.AppTextFieldDefaults
import com.truckerload.presentation.theme.AppTypography
import com.truckerload.presentation.theme.TruckerLoadTheme

enum class PeriodFilterStyle {
    /** Standalone outlined field (field / no hero). */
    Field,

    /** Nested pill inside the forest hero card (Gemini canvas). */
    HeroPill,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomePeriodFilterDropdown(
    currentFilter: LoadFilter,
    selectedYear: Int?,
    selectedDateLabel: String,
    selectedWeekLabel: String,
    selectedMonthLabel: String = "",
    onFilterSelected: (LoadFilter) -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenMonthPicker: () -> Unit,
    onSelectAllLoads: () -> Unit = { onFilterSelected(LoadFilter.ALL) },
    modifier: Modifier = Modifier,
    style: PeriodFilterStyle = PeriodFilterStyle.Field,
) {
    var expanded by remember { mutableStateOf(false) }

    val displayLabel = when {
        currentFilter == LoadFilter.CALENDAR_DATE && selectedDateLabel.isNotBlank() -> selectedDateLabel

        currentFilter == LoadFilter.CALENDAR_WEEK && selectedWeekLabel.isNotBlank() -> selectedWeekLabel

        currentFilter == LoadFilter.THIS_MONTH && selectedMonthLabel.isNotBlank() -> selectedMonthLabel

        currentFilter == LoadFilter.ALL && selectedYear != null ->
            stringResource(R.string.home_year_format, selectedYear)

        else -> filterLabel(currentFilter)
    }

    when (style) {
        PeriodFilterStyle.HeroPill -> {
            Column(modifier = modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.12f))
                        .minimumInteractiveComponentSize()
                        .clickable(role = Role.Button) { expanded = true }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.home_period_filter_label),
                            style = AppTypography.Caption.copy(
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.80f),
                            ),
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 2.dp),
                        ) {
                            Icon(
                                AppIcons.CalendarMonth,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = displayLabel,
                                style = AppTypography.Subtitle.copy(
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                    }
                }
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                ) {
                    PeriodFilterMenuItems(
                        currentFilter = currentFilter,
                        selectedYear = selectedYear,
                        onFilterSelected = {
                            onFilterSelected(it)
                            expanded = false
                        },
                        onSelectAllLoads = {
                            onSelectAllLoads()
                            expanded = false
                        },
                        onOpenCalendar = {
                            expanded = false
                            onOpenCalendar()
                        },
                        onOpenMonthPicker = {
                            expanded = false
                            onOpenMonthPicker()
                        },
                    )
                }
            }
        }

        PeriodFilterStyle.Field -> {
            ExposedDropdownMenuBox(
                expanded = expanded,
                onExpandedChange = { expanded = it },
                modifier = modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                OutlinedTextField(
                    value = displayLabel,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.home_period_filter_label)) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                    leadingIcon = {
                        IconButton(
                            onClick = onOpenCalendar,
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                AppIcons.CalendarMonth,
                                contentDescription = stringResource(R.string.home_filter_calendar),
                            )
                        }
                    },
                    modifier = Modifier
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth(),
                    colors = AppTextFieldDefaults.outlined(),
                )
                ExposedDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                ) {
                    PeriodFilterMenuItems(
                        currentFilter = currentFilter,
                        selectedYear = selectedYear,
                        onFilterSelected = {
                            onFilterSelected(it)
                            expanded = false
                        },
                        onSelectAllLoads = {
                            onSelectAllLoads()
                            expanded = false
                        },
                        onOpenCalendar = {
                            expanded = false
                            onOpenCalendar()
                        },
                        onOpenMonthPicker = {
                            expanded = false
                            onOpenMonthPicker()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun PeriodFilterMenuItems(
    currentFilter: LoadFilter,
    selectedYear: Int?,
    onFilterSelected: (LoadFilter) -> Unit,
    onSelectAllLoads: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenMonthPicker: () -> Unit,
) {
    val allLoadsSelected = currentFilter == LoadFilter.ALL && selectedYear == null
    val monthSelected = currentFilter == LoadFilter.THIS_MONTH
    val calendarSelected = currentFilter == LoadFilter.CALENDAR_WEEK ||
        currentFilter == LoadFilter.CALENDAR_DATE
    periodMenuItem(R.string.home_filter_this_week, currentFilter == LoadFilter.THIS_WEEK) {
        onFilterSelected(LoadFilter.THIS_WEEK)
    }
    periodMenuItem(R.string.home_filter_yesterday, currentFilter == LoadFilter.YESTERDAY) {
        onFilterSelected(LoadFilter.YESTERDAY)
    }
    periodMenuItem(R.string.home_filter_last_week, currentFilter == LoadFilter.LAST_WEEK) {
        onFilterSelected(LoadFilter.LAST_WEEK)
    }
    DropdownMenuItem(
        text = { Text(stringResource(R.string.home_filter_month)) },
        onClick = onOpenMonthPicker,
        trailingIcon = trailingCheck(monthSelected),
    )
    periodMenuItem(R.string.home_filter_all_loads, allLoadsSelected, onSelectAllLoads)
    periodMenuItem(R.string.home_filter_dispute, currentFilter == LoadFilter.DISPUTE) {
        onFilterSelected(LoadFilter.DISPUTE)
    }
    DropdownMenuItem(
        text = { Text(stringResource(R.string.home_filter_calendar)) },
        onClick = onOpenCalendar,
        trailingIcon = trailingCheck(calendarSelected),
    )
}

@Composable
private fun trailingCheck(selected: Boolean): (@Composable () -> Unit)? = if (selected) {
    { Icon(AppIcons.Check, contentDescription = null) }
} else {
    null
}

@Composable
private fun periodMenuItem(labelRes: Int, selected: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(stringResource(labelRes)) },
        onClick = onClick,
        trailingIcon = trailingCheck(selected),
    )
}

@Composable
private fun filterLabel(filter: LoadFilter): String = when (filter) {
    LoadFilter.THIS_WEEK -> stringResource(R.string.home_filter_this_week)
    LoadFilter.YESTERDAY -> stringResource(R.string.home_filter_yesterday)
    LoadFilter.LAST_WEEK -> stringResource(R.string.home_filter_last_week)
    LoadFilter.THIS_MONTH -> stringResource(R.string.home_filter_month)
    LoadFilter.DISPUTE -> stringResource(R.string.home_filter_dispute)
    LoadFilter.CALENDAR_WEEK, LoadFilter.CALENDAR_DATE -> stringResource(R.string.home_filter_calendar)
    LoadFilter.ALL -> stringResource(R.string.home_filter_all_loads)
    LoadFilter.TODAY -> stringResource(R.string.home_filter_today)
    LoadFilter.NOT_DELIVERED -> stringResource(R.string.home_filter_not_delivered)
    LoadFilter.DATE_RANGE -> stringResource(R.string.home_calendar_tab_range)
}

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomePeriodFilterHeroPreview() {
    TruckerLoadTheme(darkTheme = isSystemInDarkTheme(), dynamicColor = false) {
        PeriodFilterPreviewBody()
    }
}

@Preview(name = "Dynamic", showBackground = true)
@Composable
private fun HomePeriodFilterDynamicPreview() {
    TruckerLoadTheme(darkTheme = false, dynamicColor = true) {
        PeriodFilterPreviewBody()
    }
}

@Composable
private fun PeriodFilterPreviewBody() {
    Box(
        modifier = Modifier
            .background(MaterialTheme.colorScheme.primary)
            .padding(16.dp),
    ) {
        HomePeriodFilterDropdown(
            currentFilter = LoadFilter.THIS_WEEK,
            selectedYear = null,
            selectedDateLabel = "",
            selectedWeekLabel = "",
            onFilterSelected = {},
            onOpenCalendar = {},
            onOpenMonthPicker = {},
            style = PeriodFilterStyle.HeroPill,
        )
    }
}
