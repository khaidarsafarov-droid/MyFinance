package com.truckerload.presentation.screens.settings

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.presentation.components.BotStatusBadge
import com.truckerload.presentation.theme.LocalTruckColors

/** Status dot + the real reason, «Последняя проверка», and (once a key is set) the delay hint. */
@Composable
internal fun TelegramBotStatusBlock(
    state: TelegramBotState,
    lastCheckMs: Long,
    showDelayHint: Boolean,
    delayExpanded: Boolean,
    onToggleDelay: () -> Unit,
) {
    val tc = LocalTruckColors.current
    val context = LocalContext.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BotStatusBadge(active = state.answers)
        Text(
            text = stringResource(state.labelRes),
            style = MaterialTheme.typography.bodySmall,
            color = if (state.answers) tc.AccentProfit else tc.TextSecondary,
        )
    }
    if (state.showsLastCheck) {
        Text(
            text = TelegramBotStatus.lastCheckText(context, lastCheckMs),
            style = MaterialTheme.typography.bodySmall,
            color = tc.TextSecondary,
        )
    }
    if (showDelayHint) TelegramDelayHint(context, delayExpanded, onToggleDelay)
}

/**
 * One line about how fast the bot answers, and a gold link that opens the reasons and the
 * battery-restrictions button. Silence from the bot is mostly the phone sleeping, not a fault.
 */
@Composable
private fun TelegramDelayHint(context: Context, expanded: Boolean, onToggle: () -> Unit) {
    val tc = LocalTruckColors.current
    Text(
        text = stringResource(R.string.settings_telegram_delay_note),
        style = MaterialTheme.typography.bodySmall,
        color = tc.TextSecondary,
    )
    Text(
        text = stringResource(R.string.settings_telegram_delay_link),
        style = MaterialTheme.typography.bodyMedium,
        color = tc.AccentPrimary,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onToggle)
            .padding(vertical = 12.dp),
    )
    if (expanded) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(tc.Background.copy(alpha = 0.5f))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_telegram_delay_details),
                style = MaterialTheme.typography.bodySmall,
                color = tc.TextSecondary,
            )
            BatteryOptimizationContent(context = context, tc = tc)
        }
    }
}
