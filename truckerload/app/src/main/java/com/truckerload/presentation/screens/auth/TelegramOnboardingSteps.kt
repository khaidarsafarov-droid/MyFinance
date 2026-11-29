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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.data.preferences.SettingsDataStore
import com.truckerload.presentation.screens.settings.TelegramPairingBlock
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.components.TlButton as Button
import com.truckerload.presentation.components.TlOutlinedButton as OutlinedButton

/** BotFather steps, the key field and «Подключить бота». */
@Composable
internal fun TelegramOnboardingTokenStep(onSaved: () -> Unit, onLater: () -> Unit) {
    val tc = LocalTruckColors.current
    val context = LocalContext.current
    val state = rememberTelegramTokenSaveState()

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
        enabled = !state.saving,
    ) {
        Text(stringResource(R.string.telegram_onboarding_open_botfather))
    }
    TelegramTokenField(value = state.input, onValueChange = state::edit, enabled = !state.saving)
    state.error?.let {
        Text(it, color = tc.AccentExpense, style = MaterialTheme.typography.bodySmall)
    }
    Button(
        onClick = { state.save(onSaved) },
        modifier = Modifier.fillMaxWidth().height(52.dp),
        enabled = state.input.isNotBlank() && !state.saving,
    ) {
        val label = if (state.saving) R.string.settings_telegram_checking else R.string.telegram_onboarding_save
        Text(stringResource(label))
    }
    TextButton(
        onClick = { if (!state.saving) onLater() },
        modifier = Modifier.fillMaxWidth(),
        enabled = !state.saving,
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
        // How fast to expect an answer, so a quiet bot in the first minutes is not read as broken.
        Text(
            text = stringResource(R.string.telegram_onboarding_paired_delay),
            style = MaterialTheme.typography.bodyMedium,
            color = tc.TextSecondary,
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
        openLabel = R.string.telegram_onboarding_open_bot_start,
    )
    status?.let {
        Text(it, style = MaterialTheme.typography.bodySmall, color = tc.TextSecondary)
    }
    TextButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.telegram_onboarding_pair_later), color = tc.TextSecondary)
    }
}
