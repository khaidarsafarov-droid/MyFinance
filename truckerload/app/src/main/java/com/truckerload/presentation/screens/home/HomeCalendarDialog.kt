package com.truckerload.presentation.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.presentation.components.LoadCalendarWithDots
import com.truckerload.presentation.components.TlButton
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.utils.getWeekNumberAndYearFromDate
import com.truckerload.utils.getWeekRange

private const val TAB_DAY = 0
private const val TAB_WEEK = 1
private const val TAB_RANGE = 2

/** Orders two ISO dates so the earlier one comes first. */
internal fun orderedRange(a: String, b: String): Pair<String, String> = if (a <= b) a to b else b to a

/**
 * Adds a tapped day to the range selection: first tap sets the start, second tap completes the
 * range (either order); a third tap starts over.
 */
internal fun nextRangeSelection(start: String?, end: String?, tapped: String): Pair<String?, String?> = when {
    start == null || end != null -> tapped to null
    else -> orderedRange(start, tapped)
}

/** "Dec 1 - Dec 14" label for a date range, capitalized like the week headers. */
internal fun dateRangeLabel(start: String, end: String): String = HomeWeekGrouping.rangeLabel(start, end)

/** Calendar dialog collects [HomeViewModel.calendarDatesWithLoads] only while visible. */
@Suppress("LongMethod")
@Composable
@Suppress("LongMethod", "MaxLineLength")
internal fun HomeCalendarDialog(
    viewModel: HomeViewModel,
    calendarYear: Int,
    calendarMonth: Int,
    selectedDate: String?,
    onYearMonthChange: (Int, Int) -> Unit,
    onDateSelect: (String) -> Unit,
    onWeekSelect: (start: String, end: String, label: String) -> Unit,
    onDismiss: () -> Unit,
    onRangeSelect: (start: String, end: String, label: String) -> Unit = { _, _, _ -> },
) {
    val tc = LocalTruckColors.current
    val datesWithLoads by viewModel.calendarDatesWithLoads.collectAsStateWithLifecycle()
    var tab by remember { mutableIntStateOf(TAB_DAY) }
    var rangeStart by remember { mutableStateOf<String?>(null) }
    var rangeEnd by remember { mutableStateOf<String?>(null) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = tc.CardBackground,
            modifier = Modifier.fillMaxWidth(0.96f),
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    stringResource(R.string.home_calendar_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = tc.TextPrimary,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                val tabs = listOf(
                    R.string.home_calendar_tab_day,
                    R.string.home_calendar_tab_week,
                    R.string.home_calendar_tab_range,
                )
                TabRow(selectedTabIndex = tab, containerColor = tc.CardBackground) {
                    tabs.forEachIndexed { index, res ->
                        Tab(
                            selected = tab == index,
                            onClick = { tab = index },
                            text = { Text(stringResource(res), maxLines = 1) },
                        )
                    }
                }
                if (tab == TAB_RANGE) {
                    Text(
                        text = when {
                            rangeStart == null -> stringResource(R.string.home_calendar_range_pick_start)
                            rangeEnd == null -> stringResource(R.string.home_calendar_range_pick_end)
                            else -> dateRangeLabel(rangeStart.orEmpty(), rangeEnd.orEmpty())
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = tc.TextSecondary,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                LoadCalendarWithDots(
                    year = calendarYear,
                    month = calendarMonth,
                    datesWithLoads = datesWithLoads,
                    selectedDate = if (tab == TAB_RANGE) rangeStart else selectedDate,
                    onDateSelect = { date ->
                        when (tab) {
                            TAB_DAY -> onDateSelect(date)

                            TAB_WEEK -> {
                                val (week, year) = getWeekNumberAndYearFromDate(date)
                                val (start, end, label) = getWeekRange(week, year)
                                onWeekSelect(start, end, label)
                            }

                            else -> {
                                val (s, e) = nextRangeSelection(rangeStart, rangeEnd, date)
                                rangeStart = s
                                rangeEnd = e
                            }
                        }
                    },
                    onMonthChange = onYearMonthChange,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TlButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).defaultMinSize(minWidth = 96.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.common_close),
                            maxLines = 1,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (tab == TAB_RANGE) {
                        val start = rangeStart
                        TlButton(
                            onClick = {
                                if (start != null) {
                                    val end = rangeEnd ?: start
                                    onRangeSelect(start, end, dateRangeLabel(start, end))
                                }
                            },
                            enabled = start != null,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = stringResource(R.string.home_calendar_range_apply),
                                maxLines = 1,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}
