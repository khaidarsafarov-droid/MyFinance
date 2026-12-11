@file:Suppress("ktlint", "MaxLineLength")

package com.truckerload.presentation.screens.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.finance.FinanceMath
import com.truckerload.domain.ratemap.RateMapDirection
import com.truckerload.domain.ratemap.RateMapLoad
import com.truckerload.domain.ratemap.RateMapMilesBasis
import com.truckerload.domain.ratemap.RateMapRating
import com.truckerload.domain.ratemap.RateMapStateStat
import com.truckerload.presentation.components.getStateDisplayName
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.utils.MoneyFormat

private const val CENTS = 100.0

/** Footnote for loads whose state for this direction is outside the US (or unknown). */
@Composable
internal fun CrossBorderNote(excluded: Int) {
    if (excluded <= 0) return
    Text(
        text = stringResource(R.string.rate_map_cross_border, excluded),
        style = MaterialTheme.typography.bodySmall,
        color = LocalTruckColors.current.TextLabel,
    )
}

@Composable
internal fun SelectedStateSection(uiState: MapUiState) {
    val stat = uiState.result.state(uiState.selectedStateCode) ?: return
    SelectedStateCard(stat = stat, direction = uiState.prefs.direction)
    if (uiState.view.recent.isNotEmpty()) {
        Text(
            text = stringResource(R.string.rate_map_recent_title),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = LocalTruckColors.current.TextPrimary,
        )
        uiState.view.recent.forEach { RecentLoadRow(it, uiState.prefs.milesBasis) }
    }
}

@Composable
private fun SelectedStateCard(stat: RateMapStateStat, direction: RateMapDirection) {
    val tc = LocalTruckColors.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = tc.CardBackground),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(
                    if (direction == RateMapDirection.OUTBOUND) R.string.rate_map_state_outbound else R.string.rate_map_state_inbound,
                    getStateDisplayName(stat.code),
                    stat.code,
                ),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = tc.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${rpmText(stat.allMilesRpmCents)} · ${stringResource(R.string.rate_map_kpi_loaded)} ${rpmText(stat.loadedRpmCents)} · " +
                    pluralStringResource(R.plurals.map_trip_count, stat.trips, stat.trips),
                style = MaterialTheme.typography.bodyMedium,
                color = tc.TextPrimary,
            )
            Text(
                text = stringResource(
                    R.string.rate_map_state_totals,
                    MoneyFormat.formatCurrency(stat.rateCents / CENTS),
                    MoneyFormat.formatMiles(stat.loadedMiles),
                    MoneyFormat.formatMiles(stat.deadheadMiles),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = tc.TextSecondary,
            )
            RatingLine(stat)
        }
    }
}

@Composable
private fun RatingLine(stat: RateMapStateStat) {
    val tc = LocalTruckColors.current
    val (text, color) = when (stat.rating) {
        RateMapRating.LOW_DATA -> stringResource(R.string.rate_map_low_data_note) to tc.TextLabel
        RateMapRating.ABOVE -> stringResource(R.string.rate_map_vs_avg, signedPercent(stat.deltaPercent)) to tc.AccentProfit
        RateMapRating.BELOW -> stringResource(R.string.rate_map_vs_avg, signedPercent(stat.deltaPercent)) to tc.AccentExpense
        RateMapRating.AVERAGE -> stringResource(R.string.rate_map_vs_avg, signedPercent(stat.deltaPercent)) to tc.TextSecondary
    }
    Text(text = text, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

private fun signedPercent(p: Int): String = if (p > 0) "+$p%" else "$p%"

@Composable
private fun RecentLoadRow(load: RateMapLoad, basis: RateMapMilesBasis) {
    val miles = if (basis == RateMapMilesBasis.ALL_MILES) load.loadedMiles + load.deadheadMiles else load.loadedMiles
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "${load.businessDate} · ${load.originState.orDash()} → ${load.destState.orDash()} · " +
                "${MoneyFormat.formatCurrency(load.rateCents / CENTS)} · ${rpmText(FinanceMath.perMileCents(load.rateCents, miles))}",
            style = MaterialTheme.typography.bodySmall,
            color = LocalTruckColors.current.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

private fun String?.orDash(): String = this?.trim()?.uppercase()?.takeIf { it.isNotEmpty() } ?: "—"
