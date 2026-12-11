@file:Suppress("ktlint", "MaxLineLength")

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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.ratemap.RateMapDirection
import com.truckerload.domain.ratemap.RateMapMilesBasis
import com.truckerload.domain.ratemap.RateMapPeriod
import com.truckerload.presentation.components.EmptyState
import com.truckerload.presentation.components.EmptyStateButton
import com.truckerload.presentation.components.GoogleMapsHeatmapCard
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.AppFilterChip
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.utils.MoneyFormat

private const val CENTS_PER_DOLLAR = 100.0
private const val MAP_HEIGHT_DP = 440

/** Callbacks of the Rate map screen. */
internal class MapActions(
    val onPeriod: (RateMapPeriod) -> Unit,
    val onDirection: (RateMapDirection) -> Unit,
    val onBasis: (RateMapMilesBasis) -> Unit,
    val onStateSelected: (String) -> Unit,
    val onExpand: () -> Unit,
    val onAddLoad: () -> Unit,
)

@Composable
internal fun MapScreenColumn(padding: PaddingValues, uiState: MapUiState, showToolbarTitle: Boolean, showMap: Boolean, actions: MapActions) {
    val view = uiState.view
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (showToolbarTitle) MapEmbeddedTitle()
        MapPeriodSelector(selected = view.period, onSelect = actions.onPeriod)
        MapModeRow(prefsDirection = uiState.prefs.direction, basis = uiState.prefs.milesBasis, actions = actions)
        view.widenedFrom?.let { MapWidenHint(from = it, to = view.period) }
        if (uiState.result.tripCount == 0) {
            MapEmptyContent(hasAnyLoads = uiState.hasAnyLoads, onAddLoad = actions.onAddLoad)
            CrossBorderNote(uiState.result.excludedCount)
        } else {
            RateMapKpis(uiState)
            MapRatesHint(uiState.prefs.direction)
            MapCanvas(showMap = showMap, uiState = uiState, actions = actions)
            CrossBorderNote(uiState.result.excludedCount)
            SelectedStateSection(uiState)
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun MapEmbeddedTitle() {
    Text(
        text = stringResource(R.string.map_title),
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        color = LocalTruckColors.current.TextPrimary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun MapWidenHint(from: RateMapPeriod, to: RateMapPeriod) {
    Text(
        text = stringResource(R.string.rate_map_widened, stringResource(periodLabelRes(from)), stringResource(periodLabelRes(to))),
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
            EmptyStateButton(label = stringResource(R.string.home_add_load_button), onClick = onAddLoad, icon = AppIcons.Add)
        },
    )
}

@Composable
private fun MapRatesHint(direction: RateMapDirection) {
    val tc = LocalTruckColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(imageVector = AppIcons.Info, contentDescription = null, tint = tc.TextSecondary, modifier = Modifier.padding(top = 2.dp).size(18.dp))
        Text(
            text = stringResource(if (direction == RateMapDirection.OUTBOUND) R.string.rate_map_hint_outbound else R.string.rate_map_hint_inbound),
            style = MaterialTheme.typography.bodySmall,
            color = tc.TextSecondary,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun MapCanvas(showMap: Boolean, uiState: MapUiState, actions: MapActions) {
    Box(modifier = Modifier.fillMaxWidth().height(MAP_HEIGHT_DP.dp)) {
        if (showMap) {
            GoogleMapsHeatmapCard(
                metrics = uiState.view.metrics,
                selectedCode = uiState.selectedStateCode,
                refreshing = false,
                onStateSelected = actions.onStateSelected,
                modifier = Modifier.fillMaxSize(),
                onExpandClick = actions.onExpand,
            )
        }
    }
}

@Composable
private fun RateMapKpis(uiState: MapUiState) {
    val r = uiState.result
    val tc = LocalTruckColors.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = tc.CardBackground),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Kpi(label = stringResource(R.string.rate_map_kpi_all_miles), value = rpmText(r.allMilesRpmCents), emphasized = true)
            Kpi(label = stringResource(R.string.rate_map_kpi_loaded), value = rpmText(r.loadedRpmCents), emphasized = false)
            Kpi(
                label = stringResource(R.string.rate_map_kpi_trips),
                value = pluralStringResource(R.plurals.map_trip_count, r.tripCount, r.tripCount),
                emphasized = false,
            )
        }
    }
}

@Composable
private fun Kpi(label: String, value: String, emphasized: Boolean) {
    val tc = LocalTruckColors.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = tc.TextLabel, maxLines = 1)
        Text(
            text = value,
            style = if (emphasized) MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.titleSmall,
            color = if (emphasized) tc.AccentPrimary else tc.TextPrimary,
            maxLines = 1,
        )
    }
}

/** "$2.40/mi" (or /km), "—" when there are no miles. */
internal fun rpmText(cents: Long?): String = cents?.let { MoneyFormat.formatRpm(it / CENTS_PER_DOLLAR) } ?: "—"

@Composable
private fun MapPeriodSelector(selected: RateMapPeriod, onSelect: (RateMapPeriod) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RateMapPeriod.entries.forEach { period ->
            AppFilterChip(
                selected = period == selected,
                onClick = { onSelect(period) },
                label = { Text(text = stringResource(periodLabelRes(period)), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            )
        }
    }
}

@Composable
private fun MapModeRow(prefsDirection: RateMapDirection, basis: RateMapMilesBasis, actions: MapActions) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ModeChip(R.string.rate_map_outbound, prefsDirection == RateMapDirection.OUTBOUND) { actions.onDirection(RateMapDirection.OUTBOUND) }
        ModeChip(R.string.rate_map_inbound, prefsDirection == RateMapDirection.INBOUND) { actions.onDirection(RateMapDirection.INBOUND) }
        ModeChip(R.string.rate_map_basis_all, basis == RateMapMilesBasis.ALL_MILES) { actions.onBasis(RateMapMilesBasis.ALL_MILES) }
        ModeChip(R.string.rate_map_basis_loaded, basis == RateMapMilesBasis.LOADED_ONLY) { actions.onBasis(RateMapMilesBasis.LOADED_ONLY) }
    }
}

@Composable
private fun ModeChip(labelRes: Int, selected: Boolean, onClick: () -> Unit) {
    AppFilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(text = stringResource(labelRes), maxLines = 1, overflow = TextOverflow.Ellipsis) },
    )
}

internal fun periodLabelRes(period: RateMapPeriod): Int = when (period) {
    RateMapPeriod.WEEK -> R.string.map_period_week
    RateMapPeriod.MONTH -> R.string.map_period_month
    RateMapPeriod.QUARTER -> R.string.rate_map_period_quarter
    RateMapPeriod.YTD -> R.string.rate_map_period_ytd
    RateMapPeriod.ALL -> R.string.rate_map_period_all
}
