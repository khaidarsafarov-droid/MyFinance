package com.truckerload.presentation.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.AppFilterChip
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.utils.getCurrentWeekNumberAndYear
import com.truckerload.utils.getWeekLabelShort
import com.truckerload.utils.getWeekRange
import com.truckerload.utils.getWeeksInMonth
import java.time.format.TextStyle
import java.util.Calendar

/**
 * Pick a calendar month for Home totals, then optionally drill into
 * trucking weeks that end in that month (typically 4–5).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HomeMonthWeekPickerDialog(
    initialYear: Int,
    initialMonth: Int,
    selectedWeekStart: String?,
    onSelectMonth: (year: Int, month: Int) -> Unit,
    onSelectWeek: (year: Int, month: Int, weekNumber: Int, weekYear: Int) -> Unit,
    onDismiss: () -> Unit,
    availableYears: List<Int> = emptyList(),
) {
    val tc = LocalTruckColors.current
    val locale = LocalLocale.current.platformLocale
    val today = remember { Calendar.getInstance() }
    val todayYear = today.get(Calendar.YEAR)
    val maxMonth = today.get(Calendar.MONTH) + 1
    val yearBounds = remember(availableYears, todayYear, initialYear) {
        monthPickerYearBounds(availableYears, todayYear, initialYear)
    }
    val minYear = yearBounds.first
    val maxYear = yearBounds.last

    var year by remember(initialYear, minYear, maxYear) {
        mutableIntStateOf(initialYear.coerceIn(minYear, maxYear))
    }
    var month by remember(initialMonth, initialYear) {
        mutableIntStateOf(initialMonth.coerceIn(1, 12))
    }

    val months = remember(year, maxYear, todayYear, maxMonth) {
        val last = if (year == todayYear) maxMonth else 12
        (1..last).toList()
    }
    LaunchedEffect(year, months) {
        if (month !in months) {
            month = months.last()
        }
    }

    val weeks = remember(year, month) { getWeeksInMonth(year, month) }
    val (currentWeekNumber, currentWeekYear) = remember { getCurrentWeekNumberAndYear() }
    val spillMonths = remember(weeks, month, year, locale) {
        weeks.mapNotNull { (weekNumber, weekYear) ->
            weekSpillMonthNames(weekNumber, weekYear, month, year, locale)
        }.flatMap { it.split(", ") }.toCollection(LinkedHashSet())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tc.CardBackground,
        titleContentColor = tc.TextPrimary,
        textContentColor = tc.TextPrimary,
        title = { Text(stringResource(R.string.home_month_picker_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(
                        onClick = { if (year > minYear) year -= 1 },
                        enabled = year > minYear,
                    ) {
                        Icon(
                            AppIcons.ChevronLeft,
                            contentDescription = stringResource(R.string.a11y_previous_year),
                            tint = tc.TextPrimary,
                        )
                    }
                    Text(
                        text = year.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        color = tc.TextPrimary,
                    )
                    IconButton(
                        onClick = { if (year < maxYear) year += 1 },
                        enabled = year < maxYear,
                    ) {
                        Icon(
                            AppIcons.ChevronRight,
                            contentDescription = stringResource(R.string.a11y_next_year),
                            tint = tc.TextPrimary,
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.home_month_picker_months),
                    style = MaterialTheme.typography.labelMedium,
                    color = tc.TextSecondary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    months.forEach { m ->
                        AppFilterChip(
                            selected = month == m,
                            onClick = { month = m },
                            label = { Text(standaloneMonthName(m, locale, TextStyle.SHORT_STANDALONE)) },
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.home_month_picker_weeks),
                    style = MaterialTheme.typography.labelMedium,
                    color = tc.TextSecondary,
                    modifier = Modifier.padding(top = 4.dp),
                )
                AppFilterChip(
                    selected = selectedWeekStart.isNullOrBlank(),
                    onClick = {
                        onSelectMonth(year, month)
                        onDismiss()
                    },
                    label = { Text(stringResource(R.string.home_month_whole)) },
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    weeks.forEachIndexed { index, (weekNumber, weekYear) ->
                        val isCurrent = weekNumber == currentWeekNumber && weekYear == currentWeekYear
                        val weekStart = getWeekRange(weekNumber, weekYear).first
                        val isSelected = selectedWeekStart == weekStart
                        val shortLabel = getWeekLabelShort(weekNumber, weekYear)
                        val label = if (isCurrent) {
                            stringResource(R.string.home_month_picker_current_week, shortLabel)
                        } else {
                            stringResource(R.string.home_month_week_n, index + 1, shortLabel)
                        }
                        AppFilterChip(
                            selected = isSelected,
                            onClick = {
                                onSelectWeek(year, month, weekNumber, weekYear)
                                onDismiss()
                            },
                            label = { Text(label) },
                        )
                    }
                }
                if (spillMonths.isNotEmpty()) {
                    Text(
                        text = stringResource(
                            R.string.home_calendar_week_spills,
                            spillMonths.joinToString(", "),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = tc.TextSecondary,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_close), color = tc.AccentPrimary)
            }
        },
    )
}
