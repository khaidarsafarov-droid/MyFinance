@file:Suppress("MaxLineLength")

package com.truckerload.presentation.screens.analytics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.analytics.RouteDisplayHelper
import com.truckerload.domain.finance.MyNumbersView
import com.truckerload.domain.model.Load
import com.truckerload.domain.model.analytics.DailyData
import com.truckerload.domain.model.analytics.WeekData
import com.truckerload.presentation.components.LoadCard
import com.truckerload.presentation.components.charts.DailyDistributionChart
import com.truckerload.presentation.components.charts.TopRoutesBarChart
import com.truckerload.presentation.components.charts.WeeklyRevenueLineChart
import com.truckerload.presentation.screens.expenses.goldChipColors
import com.truckerload.presentation.theme.AppFilterChip
import com.truckerload.presentation.theme.BentoGlassCard
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.utils.MyNumbersExport
import java.time.format.TextStyle

private const val CENTS = 100.0
private const val TOP_ROUTES = 5
private const val ROUTE_POOL = 50

@Composable
private fun CardTitle(title: String, hint: String) {
    val tc = LocalTruckColors.current
    Text(title, style = MaterialTheme.typography.titleMedium, color = tc.TextPrimary, fontWeight = FontWeight.SemiBold)
    Text(hint, style = MaterialTheme.typography.bodySmall, color = tc.TextSecondary, modifier = Modifier.padding(top = 4.dp))
}

@Composable
private fun <T> Toggle(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
        options.forEach { (value, label) ->
            FilterChip(selected = value == selected, onClick = { onSelect(value) }, label = { Text(label) }, colors = goldChipColors())
        }
    }
}

/** Gross | Net chart; X labels and values come from the same bucket list. Tap a bucket to drill in. */
@Suppress("LongMethod")
@Composable
fun MyNumbersChartCard(
    view: MyNumbersView,
    mode: ChartMode,
    selectedIndex: Int?,
    selectedLoads: List<Load>,
    onMode: (ChartMode) -> Unit,
    onSelect: (Int) -> Unit,
    onLoadClick: (String) -> Unit,
) {
    val tc = LocalTruckColors.current
    val points = remember(view, mode) {
        view.buckets.map { b ->
            WeekData(
                weekNumber = 0,
                year = b.bucket.from.year,
                label = MyNumbersExport.bucketLabel(b.bucket.from, b.bucket.to),
                gross = (if (mode == ChartMode.NET) b.netCents else b.grossCents) / CENTS,
                miles = 0.0,
                loadCount = b.loadIds.size,
            )
        }
    }
    BentoGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            CardTitle(stringResource(R.string.numbers_chart_title), stringResource(R.string.analytics_weekly_revenue_hint))
            if (view.showNet) {
                Toggle(
                    listOf(
                        ChartMode.GROSS to stringResource(R.string.numbers_gross),
                        ChartMode.NET to stringResource(R.string.numbers_net_short),
                    ),
                    mode,
                    onMode,
                )
            }
            WeeklyRevenueLineChart(
                weeks = points,
                selectedIndex = selectedIndex,
                onWeekSelected = onSelect,
                modifier = Modifier.padding(top = 12.dp),
            )
            if (points.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier.padding(top = 8.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    itemsIndexed(view.buckets, key = { _, b -> b.bucket.from.toString() }) { index, _ ->
                        AppFilterChip(
                            selected = selectedIndex == index,
                            onClick = { onSelect(index) },
                            label = { Text(points[index].label) },
                        )
                    }
                }
            }
            val label = selectedIndex?.let { points.getOrNull(it)?.label }
            if (label != null && selectedLoads.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.analytics_week_loads_title, label),
                    style = MaterialTheme.typography.titleSmall,
                    color = tc.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    selectedLoads.forEach { load -> LoadCard(load = load, onClick = { onLoadClick(load.id) }) }
                }
            }
        }
    }
}

/** Top routes by $/mi (default) or by gross. */
@Composable
fun MyNumbersRoutesCard(view: MyNumbersView, loads: List<Load>, sort: RouteSort, onSort: (RouteSort) -> Unit) {
    val routes = remember(view, loads, sort) {
        val ids = view.buckets.flatMap { it.loadIds }.toSet()
        val pool = RouteDisplayHelper.topRoutes(loads.filter { it.id in ids }, ROUTE_POOL)
        when (sort) {
            RouteSort.PER_MILE -> pool.filter { it.miles > 0.0 }.sortedByDescending { it.rpm }
            RouteSort.GROSS -> pool.sortedByDescending { it.gross }
        }.take(TOP_ROUTES)
    }
    BentoGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            CardTitle(stringResource(R.string.analytics_top_routes), stringResource(R.string.analytics_top_routes_hint))
            Toggle(
                listOf(
                    RouteSort.PER_MILE to stringResource(R.string.numbers_sort_per_mile),
                    RouteSort.GROSS to stringResource(R.string.numbers_gross),
                ),
                sort,
                onSort,
            )
            TopRoutesBarChart(routes = routes, modifier = Modifier.padding(top = 12.dp))
        }
    }
}

/** Weekday chart by delivery date: average per active day (default) or total. */
@Composable
fun MyNumbersWeekdayCard(view: MyNumbersView, mode: WeekdayMode, onMode: (WeekdayMode) -> Unit) {
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val daily = remember(view, mode, locale) {
        if (view.weekdays.all { it.loadCount == 0 }) {
            emptyList()
        } else {
            view.weekdays.map { d ->
                DailyData(
                    dayLabel = d.day.getDisplayName(TextStyle.SHORT, locale),
                    dayOfWeek = d.day.value % 7,
                    gross = (if (mode == WeekdayMode.TOTAL) d.totalCents else d.avgPerActiveDayCents) / CENTS,
                    loadCount = d.loadCount,
                )
            }
        }
    }
    BentoGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            CardTitle(stringResource(R.string.analytics_daily_distribution), stringResource(R.string.numbers_weekday_hint))
            Toggle(
                listOf(
                    WeekdayMode.AVG_PER_ACTIVE_DAY to stringResource(R.string.numbers_weekday_avg),
                    WeekdayMode.TOTAL to stringResource(R.string.numbers_weekday_total),
                ),
                mode,
                onMode,
            )
            DailyDistributionChart(dailyData = daily, modifier = Modifier.padding(top = 12.dp))
        }
    }
}
