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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.data.preferences.SettingsDataStore
import com.truckerload.data.preferences.TelegramTokenStore
import com.truckerload.data.remote.TelegramBotHealth
import com.truckerload.data.remote.TelegramTokenActivator
import com.truckerload.presentation.components.BotStatusBadge
import com.truckerload.presentation.components.dialogAboveIme
import com.truckerload.presentation.components.dialogBodyScroll
import com.truckerload.presentation.screens.auth.BotFatherLinks
import com.truckerload.presentation.screens.auth.TelegramTokenField
import com.truckerload.presentation.screens.auth.telegramTokenErrorText
import com.truckerload.presentation.components.TlButton as Button
import com.truckerload.presentation.components.TlOutlinedButton as OutlinedButton
import com.truckerload.presentation.theme.BentoGlassSection
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.sync.TelegramBotPoller
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Telegram bot status and key setup in Settings.
 * The key is stored in encrypted [TelegramTokenStore]; the sheet never shows it.
 * One status line, one gold action per state: Add bot → link the chat → Test.
 */
@Composable
fun TelegramSettingsSection() {
    val context = LocalContext.current
    val tc = LocalTruckColors.current
    val scope = rememberCoroutineScope()
    val tokenStore = remember { TelegramTokenStore(context) }
    val settings = remember { SettingsDataStore(context) }
    val pairedChatId by remember { settings.observeTelegramChatId() }
        .collectAsStateWithLifecycle(initialValue = null)
    var hasToken by remember { mutableStateOf(tokenStore.hasToken()) }
    var testing by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var showTokenDialog by remember { mutableStateOf(false) }
    var botActive: Boolean by remember { mutableStateOf(TelegramBotPoller.isRunning()) }

    LaunchedEffect(Unit) {
        hasToken = tokenStore.hasToken()
        botActive = TelegramBotPoller.isRunning()
    }

    if (showTokenDialog) {
        TelegramTokenDialog(
            onDismiss = { showTokenDialog = false },
            onSaved = {
                hasToken = true
                botActive = TelegramBotPoller.isRunning()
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BotStatusBadge(active = hasToken && botActive)
            Text(
                text = stringResource(
                    when {
                        !hasToken -> R.string.settings_telegram_status_not_connected
                        botActive -> R.string.settings_telegram_status_active
                        else -> R.string.settings_telegram_status_inactive
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = if (hasToken && botActive) tc.AccentProfit else tc.TextSecondary,
            )
        }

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
                            val token = tokenStore.getToken()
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
                                    TelegramBotPoller.stop(context)
                                    TelegramBotPoller.start(context)
                                    botActive = TelegramBotPoller.isRunning()
                                    context.getString(R.string.settings_telegram_ok, health.username.orEmpty())
                                }
                                health.isUnauthorized -> context.getString(R.string.settings_telegram_invalid)
                                else -> context.getString(R.string.settings_telegram_bot_unreachable)
                            }
                        }
                    }
                }
                val testLabel: @Composable RowScope.() -> Unit = {
                    Text(stringResource(if (testing) R.string.settings_telegram_checking else R.string.settings_telegram_test))
                }
                val half = Modifier.weight(1f).height(44.dp)
                // Until the chat is linked, «Открыть бота и привязать» below is the one gold action.
                if (pairedChatId != null) {
                    Button(onClick = onTest, enabled = !testing, modifier = half, content = testLabel)
                } else {
                    OutlinedButton(onClick = onTest, enabled = !testing, modifier = half, content = testLabel)
                }
                OutlinedButton(onClick = { showTokenDialog = true }, modifier = half) {
                    Text(stringResource(R.string.settings_telegram_change_token))
                }
            }
            TelegramPairingBlock(onStatus = { statusMessage = it })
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
    val context = LocalContext.current
    val tc = LocalTruckColors.current
    val scope = rememberCoroutineScope()
    var tokenInput by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var dialogError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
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
                TelegramTokenField(
                    value = tokenInput,
                    onValueChange = {
                        tokenInput = it
                        dialogError = null
                    },
                    enabled = !saving,
                )
                dialogError?.let { error ->
                    Text(text = error, style = MaterialTheme.typography.bodySmall, color = tc.AccentExpense)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (saving) return@TextButton
                    val token = tokenInput.trim()
                    if (token.isBlank()) {
                        dialogError = context.getString(R.string.settings_telegram_token_missing)
                        return@TextButton
                    }
                    scope.launch {
                        saving = true
                        dialogError = null
                        // Same shape check + Keystore-safe persist as onboarding (no junk getMe).
                        val result = TelegramTokenActivator.saveAndStart(context, token)
                        saving = false
                        result.fold(
                            onSuccess = { onSaved() },
                            onFailure = { err -> dialogError = telegramTokenErrorText(context, err) },
                        )
                    }
                },
                enabled = tokenInput.isNotBlank() && !saving,
            ) {
                Text(
                    text = stringResource(if (saving) R.string.settings_telegram_checking else R.string.common_save),
                    color = tc.AccentPrimary,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = { if (!saving) onDismiss() }, enabled = !saving) {
                Text(stringResource(R.string.common_cancel), color = tc.TextSecondary)
            }
        },
    )
}
