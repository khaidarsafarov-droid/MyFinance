package com.truckerload.presentation.screens.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.model.Load
import com.truckerload.domain.model.Penalty
import com.truckerload.domain.money.Money
import com.truckerload.presentation.theme.BentoGlassCard
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.utils.MoneyFormat

/** Rate minus every penalty on the load (GB-137 area 2 #8, same as iOS "Net"). */
internal fun netAfterPenalties(load: Load): Money = load.penalties.fold(load.totalRate) { acc, p -> acc - p.amount }

/** Penalties list and the net after them; shown only when the load has penalties. */
@Composable
internal fun LoadDetailPenaltiesSection(load: Load, modifier: Modifier = Modifier) {
    if (load.penalties.isEmpty()) return
    val tc = LocalTruckColors.current
    BentoGlassCard(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.load_penalties), style = MaterialTheme.typography.titleMedium)
            load.penalties.forEach { penalty -> PenaltyRow(penalty, tc.AccentExpense) }
            HorizontalDivider()
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.load_net_after_penalties), style = MaterialTheme.typography.labelLarge)
                Text(
                    MoneyFormat.formatCurrency(netAfterPenalties(load), decimals = 2),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun PenaltyRow(penalty: Penalty, color: Color) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(penalty.description, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text("-" + MoneyFormat.formatCurrency(penalty.amount, decimals = 2), color = color)
    }
}
