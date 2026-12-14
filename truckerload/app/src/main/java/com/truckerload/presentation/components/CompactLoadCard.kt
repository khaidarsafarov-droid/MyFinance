package com.truckerload.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.presentation.theme.LocalBrandPalette
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.utils.MoneyFormat

/**
 * Two-line compact load card (~84 dp) for long journals: date + trip, route, gross and miles.
 * Camera and scan stay available inside the load.
 */
@Composable
@Suppress("LongMethod")
fun CompactLoadCard(card: LoadCardModel, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val brand = LocalBrandPalette.current
    val tc = LocalTruckColors.current
    val rate = MoneyFormat.formatCurrency(card.totalRate, decimals = 0)
    val miles = MoneyFormat.formatDistanceNumber(card.drivenMiles)
    val route = card.originCity + " → " + card.destCity
    val status = when {
        card.isCancelled -> stringResource(R.string.load_cancel_badge)
        card.isActiveDispute -> stringResource(R.string.dispute_active)
        card.hadDispute -> stringResource(R.string.dispute_resolved)
        else -> ""
    }
    val cd = listOf(card.headerDate, card.tripId, route, rate, status).filter { it.isNotBlank() }.joinToString(", ")
    val bar = when {
        card.isActiveDispute -> tc.Danger
        card.isCancelled -> tc.Warning
        else -> null
    }
    LoadCardSurface(
        onClick = onClick,
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = cd },
    ) {
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            if (bar != null) {
                Box(modifier = Modifier.width(3.dp).fillMaxHeight().background(bar))
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 84.dp)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = card.headerDate + " · #" + card.tripId,
                        style = MaterialTheme.typography.labelLarge,
                        color = brand.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = rate,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = brand.textPrimary,
                        maxLines = 1,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = route,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = brand.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = if (status.isNotBlank()) status else miles + " " + stringResource(R.string.unit_mi),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (card.isActiveDispute) tc.Danger else brand.textSecondary,
                        maxLines = 1,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        }
    }
}
