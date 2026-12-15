package com.truckerload.presentation.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.truckerload.R
import com.truckerload.data.local.KeystoreLockedException
import com.truckerload.data.preferences.AuthStore
import com.truckerload.data.preferences.SettingsDataStore
import com.truckerload.data.preferences.TelegramTokenStore
import com.truckerload.data.remote.TelegramBotHealth
import com.truckerload.domain.premium.PremiumFeature
import com.truckerload.presentation.components.dialogAboveIme
import com.truckerload.presentation.components.dialogBodyScroll
import com.truckerload.presentation.premium.rememberPremiumAccess
import com.truckerload.presentation.screens.auth.BotFatherLinks
import com.truckerload.presentation.screens.auth.TelegramTokenField
import com.truckerload.presentation.screens.auth.rememberTelegramTokenSaveState
import com.truckerload.presentation.theme.BentoGlassSection
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.sync.TelegramBotPoller
import com.truckerload.sync.telegram.TelegramPollStatus
import com.truckerload.sync.telegram.TelegramSyncScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.truckerload.presentation.components.TlButton as Button
import com.truckerload.presentation.components.TlOutlinedButton as OutlinedButton

/**
 * Telegram bot status and key setup in Settings.
 * The key is stored in encrypted [TelegramTokenStore]; the sheet never shows it.
 * One status line, one gold action per state: Add bot → link the chat → Test.
 */
@Composable
fun TelegramSettingsSection(initiallyDelayExpanded: Boolean = false) {
    val context = LocalContext.current
    val tc = LocalTruckColors.current
    val scope = rememberCoroutineScope()
    val tokenStore = remember { TelegramTokenStore(context) }
    val settings = remember { SettingsDataStore(context) }
    val pairedChatId by remember { settings.observeTelegramChatId() }
        .collectAsStateWithLifecycle(initialValue = null)
    var hasToken by remember { mutableStateOf(false) }
    var tokenRevision by remember { mutableIntStateOf(0) }
    var testing by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var showTokenDialog by remember { mutableStateOf(false) }
    var delayExpanded by rememberSaveable { mutableStateOf(initiallyDelayExpanded) }
    val premium by rememberPremiumAccess().status.collectAsStateWithLifecycle()
    var online by remember { mutableStateOf(true) }
    var lastCheckMs by remember { mutableStateOf(0L) }
    var keyRejected by remember { mutableStateOf(false) }

    // Facts, re-read on every resume and every 10 s while the screen is in front.
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                hasToken = withContext(Dispatchers.IO) {
                    runCatching { tokenStore.hasToken() }.getOrElse { error ->
                        if (error is KeystoreLockedException) false else throw error
                    }
                }
                online = TelegramBotPoller.hasNetwork(context)
                lastCheckMs = withContext(Dispatchers.IO) { lastPollSuccessMs(context) }
                keyRejected = withContext(Dispatchers.IO) {
                    val token = runCatching { tokenStore.getToken() }.getOrDefault("")
                    com.truckerload.sync.telegram.TelegramTokenHealth.isRejected(context, token)
                }
                delay(STATUS_REFRESH_MS)
            }
        }
    }
    val botState = TelegramBotStatus.resolve(
        premium = premium.allows(PremiumFeature.TELEGRAM),
        hasToken = hasToken,
        chatLinked = pairedChatId != null,
        online = online,
        keyRejected = keyRejected,
    )

    if (showTokenDialog) {
        TelegramTokenDialog(
            onDismiss = { showTokenDialog = false },
            onSaved = {
                hasToken = true
                tokenRevision += 1
                keyRejected = false
                showTokenDialog = false
                statusMessage = context.getString(R.string.settings_telegram_saved)
            },
        )
    }

    BentoGlassSection(
        title = stringResource(R.string.settings_telegram_title),
        // How-to only while there is nothing set up; once a key exists it no longer applies.
        subtitle = if (hasToken) null else stringResource(R.string.settings_telegram_desc),
    ) {
        TelegramBotStatusBlock(
            state = botState,
            lastCheckMs = lastCheckMs,
            showDelayHint = hasToken,
            delayExpanded = delayExpanded,
            onToggleDelay = { delayExpanded = !delayExpanded },
        )

        if (hasToken) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val onTest: () -> Unit = {
                    if (!testing) {
                        scope.launch {
                            testing = true
                            statusMessage = context.getString(R.string.settings_telegram_checking)
                            val token = withContext(Dispatchers.IO) {
                                runCatching { tokenStore.getToken() }.getOrElse { error ->
                                    if (error is KeystoreLockedException) "" else throw error
                                }
                            }
                            if (token.isBlank()) {
                                testing = false
                                hasToken = false
                                statusMessage = context.getString(R.string.settings_telegram_status_not_connected)
                                return@launch
                            }
                            val health = withContext(Dispatchers.IO) { TelegramBotHealth.check(token) }
                            testing = false
                            statusMessage = when {
                                health.ok -> {
                                    com.truckerload.sync.telegram.TelegramTokenHealth.clear(context)
                                    keyRejected = false
                                    TelegramBotPoller.stop(context)
                                    TelegramBotPoller.start(context)
                                    context.getString(R.string.settings_telegram_ok, health.username.orEmpty())
                                }

                                health.isUnauthorized -> {
                                    com.truckerload.sync.telegram.TelegramTokenHealth.reportUnauthorized(token)
                                    keyRejected = true
                                    TelegramBotPoller.stop(context)
                                    context.getString(R.string.settings_telegram_key_rejected)
                                }

                                else -> context.getString(R.string.settings_telegram_bot_unreachable)
                            }
                        }
                    }
                }
                val testLabel: @Composable RowScope.() -> Unit = {
                    val label = if (testing) R.string.settings_telegram_checking else R.string.settings_telegram_test
                    Text(stringResource(label))
                }
                val half = Modifier.weight(1f).height(44.dp)
                // Until the chat is linked, «Открыть бота и привязать» below is the one gold action.
                if (pairedChatId != null) {
                    Button(onClick = onTest, enabled = !testing, modifier = half, content = testLabel)
                } else {
                    OutlinedButton(onClick = onTest, enabled = !testing, modifier = half, content = testLabel)
                }
                // A rejected key: pasting a new one from @BotFather is the main action.
                if (keyRejected) {
                    Button(onClick = { showTokenDialog = true }, modifier = half) {
                        Text(stringResource(R.string.settings_telegram_paste_new_token))
                    }
                } else {
                    OutlinedButton(onClick = { showTokenDialog = true }, modifier = half) {
                        Text(stringResource(R.string.settings_telegram_change_token))
                    }
                }
            }
            TelegramPairingBlock(onStatus = { statusMessage = it }, tokenRevision = tokenRevision)
        } else {
            Button(
                onClick = { showTokenDialog = true },
                modifier = Modifier.fillMaxWidth().height(44.dp),
            ) {
                Text(stringResource(R.string.settings_telegram_add_bot))
            }
            OutlinedButton(
                onClick = { BotFatherLinks.open(context) },
                modifier = Modifier.fillMaxWidth().height(44.dp),
            ) {
                Text(stringResource(R.string.telegram_onboarding_open_botfather))
            }
        }

        statusMessage?.let { message ->
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = tc.TextSecondary,
            )
        }
    }
}

@Composable
private fun TelegramTokenDialog(onDismiss: () -> Unit, onSaved: () -> Unit) {
    val tc = LocalTruckColors.current
    val state = rememberTelegramTokenSaveState()

    AlertDialog(
        onDismissRequest = { if (!state.saving) onDismiss() },
        modifier = Modifier.dialogAboveIme(),
        containerColor = tc.CardBackground,
        titleContentColor = tc.TextPrimary,
        textContentColor = tc.TextPrimary,
        title = { Text(stringResource(R.string.settings_telegram_dialog_title)) },
        text = {
            Column(
                modifier = Modifier.dialogBodyScroll(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_telegram_dialog_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = tc.TextSecondary,
                )
                TelegramTokenField(value = state.input, onValueChange = state::edit, enabled = !state.saving)
                state.error?.let { error ->
                    Text(text = error, style = MaterialTheme.typography.bodySmall, color = tc.AccentExpense)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { state.save(onSaved) },
                enabled = state.input.isNotBlank() && !state.saving,
            ) {
                val label = if (state.saving) R.string.settings_telegram_checking else R.string.common_save
                Text(
                    text = stringResource(label),
                    color = tc.AccentPrimary,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = { if (!state.saving) onDismiss() }, enabled = !state.saving) {
                Text(stringResource(R.string.common_cancel), color = tc.TextSecondary)
            }
        },
    )
}

private const val STATUS_REFRESH_MS = 10_000L

/** Time of the last successful poll for the signed-in account, 0 when there is none yet. */
private fun lastPollSuccessMs(context: android.content.Context): Long {
    val userId = AuthStore(context).currentUserIdOrNull() ?: return 0L
    return TelegramPollStatus.lastSuccessMs(TelegramSyncScheduler.telegramSyncPrefs(context, userId))
}
