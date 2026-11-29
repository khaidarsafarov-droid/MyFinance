package com.truckerload.presentation.screens.auth

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.data.preferences.SettingsDataStore
import com.truckerload.data.remote.TelegramTokenActivator
import com.truckerload.presentation.screens.settings.TelegramPairingBlock
import com.truckerload.presentation.theme.LocalTruckColors
import kotlinx.coroutines.launch
import com.truckerload.presentation.components.TlButton as Button
import com.truckerload.presentation.components.TlOutlinedButton as OutlinedButton

/** BotFather steps, the key field and «Подключить бота». */
@Composable
internal fun TelegramOnboardingTokenStep(onSaved: () -> Unit, onLater: () -> Unit) {
    val tc = LocalTruckColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tokenInput by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Text(
        text = stringResource(R.string.telegram_onboarding_steps_title),
        style = MaterialTheme.typography.titleSmall,
        color = tc.TextPrimary,
    )
    listOf(
        R.string.telegram_onboarding_step_1,
        R.string.telegram_onboarding_step_2,
        R.string.telegram_onboarding_step_3,
        R.string.telegram_onboarding_step_4,
    ).forEach { res ->
        Text(text = stringResource(res), style = MaterialTheme.typography.bodyMedium, color = tc.TextPrimary)
    }
    OutlinedButton(
        onClick = { BotFatherLinks.open(context) },
        modifier = Modifier.fillMaxWidth().height(48.dp),
        enabled = !saving,
    ) {
        Text(stringResource(R.string.telegram_onboarding_open_botfather))
    }
    TelegramTokenField(
        value = tokenInput,
        onValueChange = {
            tokenInput = it
            error = null
        },
        enabled = !saving,
    )
    error?.let {
        Text(it, color = tc.AccentExpense, style = MaterialTheme.typography.bodySmall)
    }
    Button(
        onClick = {
            if (saving) return@Button
            val token = tokenInput.trim()
            if (token.isBlank()) {
                error = context.getString(R.string.settings_telegram_token_missing)
                return@Button
            }
            scope.launch {
                saving = true
                error = null
                val result = TelegramTokenActivator.saveAndStart(context, token)
                saving = false
                result.fold(
                    onSuccess = {
                        tokenInput = ""
                        onSaved()
                    },
                    onFailure = { err -> error = telegramTokenErrorText(context, err) },
                )
            }
        },
        modifier = Modifier.fillMaxWidth().height(52.dp),
        enabled = tokenInput.isNotBlank() && !saving,
    ) {
        Text(
            stringResource(
                if (saving) R.string.settings_telegram_checking else R.string.telegram_onboarding_save,
            ),
        )
    }
    TextButton(
        onClick = { if (!saving) onLater() },
        modifier = Modifier.fillMaxWidth(),
        enabled = !saving,
    ) {
        Text(stringResource(R.string.telegram_onboarding_later), color = tc.TextSecondary)
    }
    Text(
        text = stringResource(R.string.telegram_onboarding_skip_hint),
        style = MaterialTheme.typography.bodySmall,
        color = tc.TextSecondary,
    )
}

/** Key is saved: link the chat with Start, then «Готово». */
@Composable
internal fun TelegramOnboardingPairStep(onDone: () -> Unit) {
    val tc = LocalTruckColors.current
    val context = LocalContext.current
    val settings = remember { SettingsDataStore(context) }
    val pairedChatId by remember { settings.observeTelegramChatId() }
        .collectAsStateWithLifecycle(initialValue = null)
    var status by rememberSaveable { mutableStateOf<String?>(null) }

    if (pairedChatId != null) {
        Text(
            text = stringResource(R.string.telegram_onboarding_paired_done),
            style = MaterialTheme.typography.titleMedium,
            color = tc.AccentProfit,
        )
        Button(onClick = onDone, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text(stringResource(R.string.telegram_onboarding_done))
        }
        return
    }

    Text(
        text = stringResource(R.string.telegram_onboarding_pair_title),
        style = MaterialTheme.typography.titleMedium,
        color = tc.TextPrimary,
    )
    Text(
        text = stringResource(R.string.telegram_onboarding_pair_body),
        style = MaterialTheme.typography.bodyLarge,
        color = tc.TextSecondary,
    )
    TelegramPairingBlock(
        onStatus = { status = it },
        openLabelRes = R.string.telegram_onboarding_open_bot_start,
    )
    status?.let {
        Text(it, style = MaterialTheme.typography.bodySmall, color = tc.TextSecondary)
    }
    TextButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.telegram_onboarding_pair_later), color = tc.TextSecondary)
    }
}
