package com.truckerload.presentation.screens.map

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.crowd.CrowdLaneAggregate
import com.truckerload.domain.crowd.CrowdRateReport
import com.truckerload.domain.crowd.CrowdStateSummary
import com.truckerload.domain.units.DisplayUnits
import com.truckerload.domain.units.MeasurementUnits
import com.truckerload.presentation.components.EmptyState
import com.truckerload.presentation.components.EmptyStateButton
import com.truckerload.presentation.components.GoogleMapsHeatmapCard
import com.truckerload.presentation.components.StateRating
import com.truckerload.presentation.components.getStateDisplayName
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.AppFilterChip
import com.truckerload.presentation.theme.LocalTruckColors
import java.util.concurrent.TimeUnit

private const val CENTS_PER_DOLLAR = 100.0

@Composable
internal fun MapScreenColumn(
    padding: PaddingValues,
    uiState: MapUiState,
    showToolbarTitle: Boolean,
    showMap: Boolean,
    onPeriod: (MapPeriod) -> Unit,
    onStateSelected: (String) -> Unit,
    onExpand: () -> Unit,
    onAddLoad: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (showToolbarTitle) {
            MapEmbeddedTitle()
        }
        MapPeriodSelector(selected = uiState.period, onSelect = onPeriod)
        if (uiState.widenedFromEmptyWeek) {
            MapWidenHint(period = uiState.period)
        }
        if (uiState.totalReports == 0) {
            MapEmptyContent(hasAnyLoads = uiState.hasAnyLoads, onAddLoad = onAddLoad)
        } else {
            MapPopulatedContent(
                uiState = uiState,
                showMap = showMap,
                onStateSelected = onStateSelected,
                onExpand = onExpand,
            )
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun MapEmbeddedTitle() {
    val tc = LocalTruckColors.current
    Text(
        text = stringResource(R.string.map_title),
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        color = tc.TextPrimary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun MapWidenHint(period: MapPeriod) {
    val res = when (period) {
        MapPeriod.MONTH -> R.string.map_empty_week_month
        MapPeriod.YEAR -> R.string.map_empty_week_year
        MapPeriod.WEEK -> return
    }
    Text(
        text = stringResource(res),
        style = MaterialTheme.typography.bodySmall,
        color = LocalTruckColors.current.TextSecondary,
    )
}

@Composable
private fun MapEmptyContent(hasAnyLoads: Boolean, onAddLoad: () -> Unit) {
    if (hasAnyLoads) {
        Text(
            text = stringResource(R.string.map_period_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = LocalTruckColors.current.TextSecondary,
        )
        return
    }
    EmptyState(
        icon = AppIcons.Place,
        title = stringResource(R.string.map_empty_title),
        message = stringResource(R.string.map_empty_body),
        primaryAction = {
            EmptyStateButton(
                label = stringResource(R.string.home_add_load_button),
                onClick = onAddLoad,
                icon = AppIcons.Add,
            )
        },
    )
}

@Composable
@Suppress("MaxLineLength")
private fun MapPopulatedContent(uiState: MapUiState, showMap: Boolean, onStateSelected: (String) -> Unit, onExpand: () -> Unit) {
    MapMetaRow(period = uiState.period, tripCount = uiState.totalReports)
    MapRatesHint()
    MapCanvas(
        showMap = showMap,
        uiState = uiState,
        onStateSelected = onStateSelected,
        onExpand = onExpand,
    )
    MapStateSection(uiState)
    if (uiState.topLanes.isNotEmpty() && uiState.selectedStateCode.isBlank()) {
        MapTopLanes(uiState)
    }
}

@Composable
private fun MapRatesHint() {
    val tc = LocalTruckColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = AppIcons.Info,
            contentDescription = null,
            tint = tc.TextSecondary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(18.dp),
        )
        Text(
            text = stringResource(
                if (DisplayUnits.isMetric) R.string.map_my_rates_hint_km else R.string.map_my_rates_hint,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = tc.TextSecondary,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun MapCanvas(showMap: Boolean, uiState: MapUiState, onStateSelected: (String) -> Unit, onExpand: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(480.dp),
    ) {
        if (showMap) {
            GoogleMapsHeatmapCard(
                metrics = uiState.metrics,
                selectedCode = uiState.selectedStateCode,
                refreshing = false,
                onStateSelected = onStateSelected,
                modifier = Modifier.fillMaxSize(),
                onExpandClick = onExpand,
            )
        }
    }
}

@Composable
private fun MapStateSection(uiState: MapUiState) {
    val summary = uiState.stateSummary ?: return
    if (summary.stateCode.isBlank()) return
    val rating = uiState.metrics.firstOrNull { it.code == summary.stateCode }?.rating
        ?: StateRating.NO_DATA
    SelectedStateCard(summary = summary, rating = rating)
    IconLabeledTitle(
        icon = AppIcons.Schedule,
        text = stringResource(R.string.map_crowd_recent_title),
    )
    if (summary.recent.isEmpty()) {
        Text(
            text = stringResource(periodEmptyRecentRes(uiState.period)),
            style = MaterialTheme.typography.bodySmall,
            color = LocalTruckColors.current.TextSecondary,
            modifier = Modifier.padding(start = 26.dp),
        )
    } else {
        summary.recent.forEach { report ->
            MyRecentRow(report = report)
        }
    }
}

@Composable
private fun SelectedStateCard(summary: CrowdStateSummary, rating: StateRating) {
    val tc = LocalTruckColors.current
    val rpmText = formatRpm(summary.avgOutboundRpm.cents / CENTS_PER_DOLLAR)
    val ratingLabel = ratingLabel(rating)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = tc.CardBackground),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(
                    R.string.map_crowd_state_header,
                    getStateDisplayName(summary.stateCode),
                    summary.stateCode,
                ),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = tc.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(
                    if (DisplayUnits.isMetric) {
                        R.string.map_crowd_state_avg_km
                    } else {
                        R.string.map_crowd_state_avg
                    },
                    rpmText,
                    pluralStringResource(
                        R.plurals.map_trip_count,
                        summary.outboundTrips,
                        summary.outboundTrips,
                    ),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = tc.TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.map_rating_format, ratingLabel),
                style = MaterialTheme.typography.labelMedium,
                color = tc.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ratingLabel(rating: StateRating): String = when (rating) {
    StateRating.GOOD -> stringResource(R.string.map_rating_good)
    StateRating.BAD -> stringResource(R.string.map_rating_bad)
    StateRating.NEUTRAL -> stringResource(R.string.map_rating_neutral)
    StateRating.NO_DATA -> stringResource(R.string.map_rating_no_data)
}

@Composable
private fun formatRpm(dollarsPerMile: Double): String {
    val shown = if (DisplayUnits.isMetric) {
        MeasurementUnits.displayRatePerDistance(dollarsPerMile)
    } else {
        dollarsPerMile
    }
    return String.format(LocalLocale.current.platformLocale, "%.2f", shown)
}

@Composable
private fun MapTopLanes(uiState: MapUiState) {
    IconLabeledTitle(
        icon = AppIcons.TrendingUp,
        text = stringResource(periodTopLanesRes(uiState.period)),
    )
    uiState.topLanes.forEach { lane ->
        TopLaneRow(lane = lane)
    }
}

@Composable
private fun MapPeriodSelector(selected: MapPeriod, onSelect: (MapPeriod) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MapPeriod.entries.forEach { period ->
            PeriodChip(period = period, selected = period == selected, onSelect = onSelect)
        }
    }
}

@Composable
private fun PeriodChip(period: MapPeriod, selected: Boolean, onSelect: (MapPeriod) -> Unit) {
    val (icon, labelRes) = when (period) {
        MapPeriod.WEEK -> AppIcons.Today to R.string.map_period_week
        MapPeriod.MONTH -> AppIcons.DateRange to R.string.map_period_month
        MapPeriod.YEAR -> AppIcons.CalendarMonth to R.string.map_period_year
    }
    AppFilterChip(
        selected = selected,
        onClick = { onSelect(period) },
        label = {
            Text(
                text = stringResource(labelRes),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        },
    )
}

@Composable
private fun MapMetaRow(period: MapPeriod, tripCount: Int) {
    val tc = LocalTruckColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = AppIcons.LocalShipping,
            contentDescription = null,
            tint = tc.AccentPrimary,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = stringResource(
                periodSubtitleRes(period),
                pluralStringResource(R.plurals.map_trip_count, tripCount, tripCount),
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = tc.TextSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}

@Composable
private fun IconLabeledTitle(icon: ImageVector, text: String) {
    val tc = LocalTruckColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tc.AccentPrimary,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = tc.TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun TopLaneRow(lane: CrowdLaneAggregate) {
    val tc = LocalTruckColors.current
    val rpm = formatRpm(lane.avgRpm.cents / CENTS_PER_DOLLAR)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = AppIcons.LocalShipping,
            contentDescription = null,
            tint = tc.TextSecondary,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = stringResource(
                if (DisplayUnits.isMetric) R.string.map_crowd_lane_row_km else R.string.map_crowd_lane_row,
                lane.fromState,
                lane.toState,
                rpm,
                pluralStringResource(R.plurals.map_trip_count, lane.tripCount, lane.tripCount),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = tc.TextSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun MyRecentRow(report: CrowdRateReport) {
    val tc = LocalTruckColors.current
    val now = System.currentTimeMillis()
    val age = formatCrowdAge(now - report.reportedAtMillis)
    val rpm = formatRpm(report.rpm.cents / CENTS_PER_DOLLAR)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = AppIcons.Schedule,
            contentDescription = null,
            tint = tc.TextSecondary,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = stringResource(
                if (DisplayUnits.isMetric) R.string.map_my_recent_row_km else R.string.map_my_recent_row,
                report.fromState,
                report.toState,
                rpm,
                age,
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = tc.TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun formatCrowdAge(ageMs: Long): String {
    val safeAge = ageMs.coerceAtLeast(0)
    val hours = TimeUnit.MILLISECONDS.toHours(safeAge)
    val dayHours = TimeUnit.DAYS.toHours(1)
    return when {
        hours < 1 -> stringResource(
            R.string.map_crowd_age_minutes,
            (safeAge / TimeUnit.MINUTES.toMillis(1)).coerceAtLeast(1),
        )

        hours < dayHours -> stringResource(R.string.map_crowd_age_hours, hours)

        else -> stringResource(
            R.string.map_crowd_age_days,
            TimeUnit.MILLISECONDS.toDays(safeAge).coerceAtLeast(1),
        )
    }
}

private fun periodSubtitleRes(period: MapPeriod): Int = when (period) {
    MapPeriod.WEEK -> R.string.map_subtitle_period_week
    MapPeriod.MONTH -> R.string.map_subtitle_period_month
    MapPeriod.YEAR -> R.string.map_subtitle_period_year
}

private fun periodTopLanesRes(period: MapPeriod): Int = when (period) {
    MapPeriod.WEEK -> R.string.map_crowd_top_lanes_week
    MapPeriod.MONTH -> R.string.map_crowd_top_lanes_month
    MapPeriod.YEAR -> R.string.map_crowd_top_lanes_year
}

private fun periodEmptyRecentRes(period: MapPeriod): Int = when (period) {
    MapPeriod.WEEK -> R.string.map_crowd_recent_empty_week
    MapPeriod.MONTH -> R.string.map_crowd_recent_empty_month
    MapPeriod.YEAR -> R.string.map_crowd_recent_empty_year
}
