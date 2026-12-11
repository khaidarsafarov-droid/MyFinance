package com.truckerload.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.week.WeekStartRuntime
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.screens.home.adjacentMonthNames
import com.truckerload.presentation.theme.LocalTruckColors
import java.text.DateFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** [showWeekSpills] = footer naming the reporting-week months; off where days are not week-based (Taxes). */
@Composable
fun LoadCalendarWithDots(
    year: Int,
    month: Int,
    datesWithLoads: Set<String>,
    selectedDate: String?,
    onDateSelect: (String) -> Unit,
    onMonthChange: (year: Int, month: Int) -> Unit,
    modifier: Modifier = Modifier,
    showWeekSpills: Boolean = true,
) {
    val tc = LocalTruckColors.current

    // Reporting week follows the loads week-start day from Settings.
    val firstDayOfWeek = WeekStartRuntime.loads.calendarDay
    val locale = LocalLocale.current.platformLocale
    val monthTitle = remember(month, locale) { monthLongLabel(month, locale) }
    val headers = remember(firstDayOfWeek, locale) { weekdayHeaders(firstDayOfWeek, locale) }
    val weeks = remember(year, month, firstDayOfWeek) {
        val cal = Calendar.getInstance(Locale.US).apply {
            this.firstDayOfWeek = firstDayOfWeek
            minimalDaysInFirstWeek = 1
            set(year, month - 1, 1)
        }
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val offset = (cal.get(Calendar.DAY_OF_WEEK) - firstDayOfWeek + 7) % 7
        cal.add(Calendar.DAY_OF_YEAR, -offset)

        val totalCells = ((daysInMonth + offset + 6) / 7) * 7
        val cells = ArrayList<Triple<Int, Int, String?>>(totalCells)
        repeat(totalCells) {
            val y = cal.get(Calendar.YEAR)
            val m = cal.get(Calendar.MONTH) + 1
            val d = cal.get(Calendar.DAY_OF_MONTH)
            val dateStr = "%04d-%02d-%02d".format(Locale.US, y, m, d)
            cells.add(Triple(d, if (m == month) 1 else 0, dateStr))
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        cells.chunked(7).map { chunk ->
            if (chunk.size == 7) chunk else chunk + List(7 - chunk.size) { Triple(0, 0, null) }
        }
    }
    val spillNames = remember(weeks, month, year, locale) {
        val overflow = weeks.flatten().mapNotNull { (_, inMonth, dateStr) ->
            dateStr.takeIf { inMonth != 1 && it != null }
        }
        adjacentMonthNames(overflow, month, year, locale)
            ?.split(", ")
            .orEmpty()
    }

    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = {
                val (ny, nm) = if (month == 1) Pair(year - 1, 12) else Pair(year, month - 1)
                onMonthChange(ny, nm)
            }) {
                Icon(
                    AppIcons.ChevronLeft,
                    contentDescription = stringResource(R.string.calendar_prev_month_cd),
                    tint = tc.TextPrimary,
                )
            }
            Text(
                text = stringResource(
                    R.string.finance_month_year_format,
                    monthTitle,
                    year,
                ),
                style = MaterialTheme.typography.titleMedium,
                color = tc.TextPrimary,
            )
            IconButton(onClick = {
                val (ny, nm) = if (month == 12) Pair(year + 1, 1) else Pair(year, month + 1)
                onMonthChange(ny, nm)
            }) {
                Icon(
                    AppIcons.ChevronRight,
                    contentDescription = stringResource(R.string.calendar_next_month_cd),
                    tint = tc.TextPrimary,
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            headers.forEach { h ->
                Text(
                    text = h,
                    style = MaterialTheme.typography.labelSmall,
                    color = tc.TextSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        weeks.forEach { week ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                week.forEach { (day, inMonth, dateStr) ->
                    val hasLoad = dateStr != null && dateStr in datesWithLoads
                    val isSelected = dateStr == selectedDate
                    val isCurrentMonth = inMonth == 1

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .heightIn(min = 48.dp)
                            .padding(2.dp)
                            .clip(MaterialTheme.shapes.small)
                            .background(
                                when {
                                    isSelected -> tc.AccentPrimary.copy(alpha = 0.3f)
                                    hasLoad && isCurrentMonth -> tc.AccentPrimary.copy(alpha = 0.15f)
                                    else -> Color.Transparent
                                },
                            )
                            .minimumInteractiveComponentSize()
                            .clickable(
                                enabled = dateStr != null && isCurrentMonth,
                            ) {
                                dateStr?.let { onDateSelect(it) }
                            }
                            .padding(4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = if (day > 0) "$day" else "",
                                style = MaterialTheme.typography.bodyMedium,
                                color = when {
                                    !isCurrentMonth -> tc.TextSecondary.copy(alpha = 0.5f)
                                    isSelected -> tc.AccentPrimary
                                    else -> tc.TextPrimary
                                },
                            )
                            if (hasLoad && isCurrentMonth) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(tc.AccentPrimary),
                                )
                            }
                        }
                    }
                }
            }
        }
        if (showWeekSpills && spillNames.isNotEmpty()) {
            Text(
                text = stringResource(
                    R.string.home_calendar_week_spills,
                    spillNames.joinToString(", "),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = tc.TextSecondary,
                modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            )
        }
    }
}

/** Stand-alone month name (nominative in Russian: «Август», not genitive «Августа»). */
private fun monthLongLabel(month: Int, locale: Locale): String {
    val cal = Calendar.getInstance(locale).apply {
        set(Calendar.MONTH, (month - 1).coerceIn(0, 11))
        set(Calendar.DAY_OF_MONTH, 1)
    }
    val raw = SimpleDateFormat("LLLL", locale).format(cal.time)
    return raw.replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
}

private fun weekdayHeaders(firstDayOfWeek: Int, locale: Locale): List<String> {
    val short = DateFormatSymbols(locale).shortWeekdays
    val sequence = buildList {
        var day = firstDayOfWeek
        repeat(7) {
            add(short.getOrNull(day).orEmpty().replace(".", ""))
            day++
            if (day > Calendar.SATURDAY) day = Calendar.SUNDAY
        }
    }
    return sequence
}
