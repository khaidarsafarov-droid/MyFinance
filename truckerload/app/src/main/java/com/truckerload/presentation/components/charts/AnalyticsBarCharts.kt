package com.truckerload.presentation.components.charts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.model.analytics.DailyData
import com.truckerload.domain.model.analytics.RouteData
import com.truckerload.domain.model.analytics.WeekData
import com.truckerload.presentation.theme.FinanceCockpitColors
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.utils.MoneyFormat

private const val DAILY_TRACK_ALPHA = 0.25f
private const val DAILY_GOLD_TAIL_ALPHA = 0.65f
private const val DAILY_BAR_MIN_FRACTION = 0.04f

@Composable
fun TopRoutesBarChart(routes: List<RouteData>, modifier: Modifier = Modifier) {
    val tc = LocalTruckColors.current
    if (routes.isEmpty()) {
        ChartEmptyState(modifier = modifier.height(160.dp))
        return
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        routes.forEach { route ->
            RouteRow(route = route)
        }
    }
}

@Composable
private fun RouteRow(route: RouteData) {
    val tc = LocalTruckColors.current

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = route.route,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = tc.TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = buildString {
                append(MoneyFormat.formatCurrency(route.gross))
                append(" • ")
                append(MoneyFormat.formatMiles(route.miles))
                append(" • ")
                append(MoneyFormat.formatRpm(route.rpm))
            },
            style = MaterialTheme.typography.bodySmall,
            color = tc.TextSecondary,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
fun DailyDistributionChart(dailyData: List<DailyData>, modifier: Modifier = Modifier) {
    val tc = LocalTruckColors.current
    if (dailyData.isEmpty()) {
        ChartEmptyState(modifier = modifier.height(180.dp))
        return
    }
    val maxGross = dailyData.maxOf { it.gross }.coerceAtLeast(1.0)

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        dailyData.forEach { day ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = weekdayLabel(day.dayOfWeek),
                    modifier = Modifier.width(36.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = tc.TextSecondary,
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(20.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(tc.GlassBorder.copy(alpha = DAILY_TRACK_ALPHA)),
                ) {
                    if (day.gross > 0) {
                        val gold = FinanceCockpitColors.SalaryAccent
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(
                                    (day.gross / maxGross).toFloat().coerceIn(DAILY_BAR_MIN_FRACTION, 1f),
                                )
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(gold, gold.copy(alpha = DAILY_GOLD_TAIL_ALPHA)),
                                    ),
                                ),
                        )
                    }
                }
                Text(
                    text = MoneyFormat.formatCurrency(day.gross),
                    modifier = Modifier
                        .width(72.dp)
                        .padding(start = 8.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = tc.TextPrimary,
                )
            }
        }
    }
}

@Composable
internal fun chartWeekDetail(week: WeekData): String {
    val loads = pluralStringResource(
        R.plurals.p0_06_chart_load_count,
        week.loadCount,
        week.loadCount,
    )
    return stringResource(
        R.string.p0_06_chart_week_detail,
        week.label,
        MoneyFormat.formatCurrency(week.gross),
        loads,
    )
}

@Composable
private fun weekdayLabel(dayOfWeek: Int): String {
    val labels = listOf(
        R.string.p0_06_weekday_sun,
        R.string.p0_06_weekday_mon,
        R.string.p0_06_weekday_tue,
        R.string.p0_06_weekday_wed,
        R.string.p0_06_weekday_thu,
        R.string.p0_06_weekday_fri,
        R.string.p0_06_weekday_sat,
    )
    return stringResource(labels[dayOfWeek.coerceIn(labels.indices)])
}
