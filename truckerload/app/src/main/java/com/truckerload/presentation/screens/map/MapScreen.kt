@file:Suppress(
    "ktlint:standard:function-signature",
    "ktlint:standard:blank-line-between-when-conditions",
    "ktlint:standard:import-ordering",
)

package com.truckerload.presentation.screens.map

import com.truckerload.presentation.icons.AppIcons

import androidx.hilt.navigation.compose.hiltViewModel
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.domain.units.DisplayUnits
import com.truckerload.domain.units.MeasurementUnits
import com.truckerload.domain.crowd.CrowdLaneAggregate
import com.truckerload.domain.crowd.CrowdRateReport
import com.truckerload.presentation.components.EmptyState
import com.truckerload.presentation.components.EmptyStateButton
import com.truckerload.presentation.components.GoogleMapsHeatmapCard
import com.truckerload.presentation.components.ScreenLoadError
import com.truckerload.presentation.components.SoftAppPageScaffold
import com.truckerload.presentation.components.getStateDisplayName
import com.truckerload.presentation.theme.AppFilterChip
import com.truckerload.presentation.theme.LocalTruckColors
import java.util.concurrent.TimeUnit
import com.truckerload.presentation.components.MapSkeleton
import com.truckerload.presentation.theme.focusAfterNavigate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(
    onBack: () -> Unit = {},
    embedded: Boolean = false,
) {
    val viewModel: MapViewModel = hiltViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    if (embedded) {
        MapScreenBody(
            padding = PaddingValues(0.dp),
            uiState = uiState,
            viewModel = viewModel,
            showToolbarTitle = true,
        )
    } else {
        SoftAppPageScaffold(
            title = stringResource(R.string.map_title),
            useDashboardHero = true,
            showBack = true,
            onBack = onBack,
            showPhoneMenu = false,
        ) { padding ->
            MapScreenBody(
                padding = padding,
                uiState = uiState,
                viewModel = viewModel,
                showToolbarTitle = false,
            )
        }
    }
}

@Composable
private fun MapScreenBody(
    padding: PaddingValues,
    uiState: MapUiState,
    viewModel: MapViewModel,
    showToolbarTitle: Boolean,
) {
    val tc = LocalTruckColors.current
    var mapFullscreen by remember { mutableStateOf(false) }
    if (uiState.isLoading) {
        MapSkeleton(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        )
        return
    }
    if (uiState.errorMessage != null) {
        ScreenLoadError(
            onRetry = viewModel::refresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        )
        return
    }
    if (uiState.totalReports == 0) {
        EmptyState(
            icon = AppIcons.Place,
            title = stringResource(R.string.map_empty_title),
            message = stringResource(R.string.map_empty_body),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            primaryAction = {
                EmptyStateButton(
                    label = stringResource(R.string.empty_retry),
                    onClick = viewModel::refresh,
                    icon = AppIcons.Refresh,
                )
            },
        )
        return
    }

    if (mapFullscreen) {
        FullscreenHeatmapDialog(
            metrics = uiState.metrics,
            selectedCode = uiState.selectedStateCode,
            onStateSelected = viewModel::setSelectedState,
            onDismiss = { mapFullscreen = false },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (showToolbarTitle) {
            Text(
                text = stringResource(R.string.map_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = tc.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        MapPeriodSelector(
            selected = uiState.period,
            onSelect = viewModel::setPeriod,
        )

        MapMetaRow(
            period = uiState.period,
            tripCount = uiState.totalReports,
        )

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

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(480.dp),
        ) {
            GoogleMapsHeatmapCard(
                metrics = uiState.metrics,
                selectedCode = uiState.selectedStateCode,
                refreshing = false,
                onStateSelected = viewModel::setSelectedState,
                modifier = Modifier.fillMaxSize(),
                onExpandClick = { mapFullscreen = true },
            )
        }

        val summary = uiState.stateSummary
        if (summary != null && summary.stateCode.isNotBlank()) {
            IconLabeledTitle(
                icon = AppIcons.Place,
                text = stringResource(
                    R.string.map_crowd_state_header,
                    getStateDisplayName(summary.stateCode),
                    summary.stateCode,
                ),
            )
            IconLabeledBody(
                icon = AppIcons.Speed,
                text = stringResource(
                    if (DisplayUnits.isMetric) R.string.map_crowd_state_avg_km else R.string.map_crowd_state_avg,
                    String.format(
                        LocalLocale.current.platformLocale,
                        "%.2f",
                        if (DisplayUnits.isMetric) {
                            MeasurementUnits.displayRatePerDistance(summary.avgOutboundRpm.cents / 100.0)
                        } else {
                            summary.avgOutboundRpm.cents / 100.0
                        },
                    ),
                    pluralStringResource(R.plurals.map_trip_count, summary.outboundTrips, summary.outboundTrips),
                ),
            )
            Spacer(Modifier.height(2.dp))
            IconLabeledTitle(
                icon = AppIcons.Schedule,
                text = stringResource(R.string.map_crowd_recent_title),
            )
            if (summary.recent.isEmpty()) {
                Text(
                    text = stringResource(periodEmptyRecentRes(uiState.period)),
                    style = MaterialTheme.typography.bodySmall,
                    color = tc.TextSecondary,
                    modifier = Modifier.padding(start = 26.dp),
                )
            } else {
                summary.recent.forEach { report ->
                    MyRecentRow(report = report)
                }
            }
        }

        if (uiState.topLanes.isNotEmpty() && uiState.selectedStateCode.isBlank()) {
            IconLabeledTitle(
                icon = AppIcons.TrendingUp,
                text = stringResource(periodTopLanesRes(uiState.period)),
            )
            uiState.topLanes.forEach { lane ->
                TopLaneRow(lane = lane)
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun MapPeriodSelector(
    selected: MapPeriod,
    onSelect: (MapPeriod) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MapPeriod.entries.forEach { period ->
            val (icon, labelRes) = when (period) {
                MapPeriod.WEEK -> AppIcons.Today to R.string.map_period_week
                MapPeriod.MONTH -> AppIcons.DateRange to R.string.map_period_month
                MapPeriod.YEAR -> AppIcons.CalendarMonth to R.string.map_period_year
            }
            AppFilterChip(
                selected = period == selected,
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
    }
}

@Composable
private fun MapMetaRow(
    period: MapPeriod,
    tripCount: Int,
) {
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
private fun IconLabeledTitle(
    icon: ImageVector,
    text: String,
) {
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
private fun IconLabeledBody(
    icon: ImageVector,
    text: String,
) {
    val tc = LocalTruckColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tc.TextSecondary,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = tc.TextSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun TopLaneRow(lane: CrowdLaneAggregate) {
    val tc = LocalTruckColors.current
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
                String.format(
                    LocalLocale.current.platformLocale,
                    "%.2f",
                    if (DisplayUnits.isMetric) {
                        MeasurementUnits.displayRatePerDistance(lane.avgRpm.cents / 100.0)
                    } else {
                        lane.avgRpm.cents / 100.0
                    },
                ),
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
                String.format(
                    LocalLocale.current.platformLocale,
                    "%.2f",
                    if (DisplayUnits.isMetric) {
                        MeasurementUnits.displayRatePerDistance(report.rpm.cents / 100.0)
                    } else {
                        report.rpm.cents / 100.0
                    },
                ),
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
    val hours = TimeUnit.MILLISECONDS.toHours(ageMs.coerceAtLeast(0))
    return when {
        hours < 1 -> stringResource(R.string.map_crowd_age_minutes, (ageMs / 60_000L).coerceAtLeast(1))
        hours < 24 -> stringResource(R.string.map_crowd_age_hours, hours)
        else -> stringResource(
            R.string.map_crowd_age_days,
            TimeUnit.MILLISECONDS.toDays(ageMs).coerceAtLeast(1),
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
