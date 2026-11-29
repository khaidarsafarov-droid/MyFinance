package com.truckerload.presentation.screens.settings

import android.content.Intent
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.data.preferences.SettingsDataStore
import com.truckerload.data.preferences.TelegramTokenStore
import com.truckerload.data.remote.TelegramBotHealth
import com.truckerload.presentation.components.TlButton as Button
import com.truckerload.presentation.components.TlOutlinedButton as OutlinedButton
import com.truckerload.presentation.theme.LocalTruckColors
import kotlinx.coroutines.launch

/**
 * Paired state with an Unlink action, or the one-time Start (`/start <code>`) needed to link.
 * While the bot's @username loads, or if Telegram cannot be reached, a status and Retry are
 * shown instead of the button silently disappearing.
 */
@Composable
fun TelegramPairingBlock(
    onStatus: (String) -> Unit,
    @StringRes openLabelRes: Int = R.string.settings_telegram_open_bot,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val tc = LocalTruckColors.current
    val scope = rememberCoroutineScope()
    val settings = remember { SettingsDataStore(context) }
    val pairedChatId by remember { settings.observeTelegramChatId() }
        .collectAsStateWithLifecycle(initialValue = null)
    var code by remember { mutableStateOf<String?>(null) }
    var botUsername by remember { mutableStateOf<String?>(null) }
    var lookup by remember { mutableStateOf(BotLookup.LOADING) }
    var attempt by remember { mutableIntStateOf(0) }

    LaunchedEffect(pairedChatId, attempt) {
        if (pairedChatId != null) return@LaunchedEffect
        code = settings.getOrCreateTelegramPairingCode()
        if (botUsername == null) {
            lookup = BotLookup.LOADING
            val token = TelegramTokenStore(context).getToken()
            if (token.isNotBlank()) {
                botUsername = TelegramBotHealth.check(token).username?.takeIf { it.isNotBlank() }
            }
        }
        lookup = if (botUsername != null) BotLookup.READY else BotLookup.FAILED
    }

    if (pairedChatId != null) {
        Text(
            text = stringResource(R.string.settings_telegram_paired),
            style = MaterialTheme.typography.bodySmall,
            color = tc.AccentProfit,
        )
        OutlinedButton(
            onClick = {
                scope.launch {
                    settings.clearTelegramChatId()
                    onStatus(resources.getString(R.string.settings_telegram_unpaired_done))
                }
            },
            modifier = Modifier.fillMaxWidth().height(44.dp),
        ) {
            Text(stringResource(R.string.settings_telegram_unpair))
        }
        return
    }

    TelegramPairingPrompt(
        code = code,
        botUsername = botUsername,
        lookup = lookup,
        openLabelRes = openLabelRes,
        onRetry = { attempt++ },
    )
}

/** Unpaired state: the code hint, then the Start deep link, a retry, or a loading line. */
@Composable
internal fun TelegramPairingPrompt(
    code: String?,
    botUsername: String?,
    lookup: BotLookup,
    @StringRes openLabelRes: Int,
    onRetry: () -> Unit,
) {
    val context = LocalContext.current
    val tc = LocalTruckColors.current
    code?.let { pairingCode ->
        Text(
            text = stringResource(R.string.settings_telegram_pair_hint, pairingCode),
            style = MaterialTheme.typography.bodySmall,
            color = tc.TextSecondary,
        )
    }
    when {
        lookup == BotLookup.READY && botUsername != null && code != null -> Button(
            onClick = {
                val link = Uri.parse("https://t.me/$botUsername?start=$code")
                runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, link).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            },
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
            Text(stringResource(openLabelRes))
        }

        lookup == BotLookup.FAILED -> {
            Text(
                text = stringResource(R.string.settings_telegram_bot_unreachable),
                style = MaterialTheme.typography.bodySmall,
                color = tc.AccentExpense,
            )
            OutlinedButton(
                onClick = onRetry,
                modifier = Modifier.fillMaxWidth().height(44.dp),
            ) {
                Text(stringResource(R.string.empty_retry))
            }
        }

        else -> BotLoadingRow()
    }
}

@Composable
private fun BotLoadingRow() {
    val tc = LocalTruckColors.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            strokeWidth = 2.dp,
            color = tc.AccentPrimary,
        )
        Text(
            text = stringResource(R.string.settings_telegram_bot_loading),
            style = MaterialTheme.typography.bodySmall,
            color = tc.TextSecondary,
        )
    }
}
