package com.truckerload.presentation.screens.auth

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.truckerload.R
import com.truckerload.data.remote.TelegramTokenActivator
import com.truckerload.presentation.theme.AppTextFieldDefaults
import com.truckerload.presentation.theme.LocalTruckColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Bot key field shared by first-run onboarding and the Settings dialog.
 * «Вставить» and the eye toggle sit inside the field, so there is no separate button below it.
 */
@Composable
internal fun TelegramTokenField(
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val tc = LocalTruckColors.current
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(R.string.settings_telegram_token_label)) },
        placeholder = { Text(stringResource(R.string.settings_telegram_token_placeholder)) },
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        enabled = enabled,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = { clipboardText(context)?.let { onValueChange(it) } },
                    enabled = enabled,
                ) {
                    Text(stringResource(R.string.settings_telegram_paste), color = tc.AccentPrimary)
                }
                val icon = if (visible) R.drawable.ic_eye_off else R.drawable.ic_eye
                val iconLabel =
                    if (visible) R.string.settings_telegram_hide_token else R.string.settings_telegram_show_token
                IconButton(onClick = { visible = !visible }, enabled = enabled) {
                    Icon(
                        painter = painterResource(icon),
                        contentDescription = stringResource(iconLabel),
                        tint = tc.TextSecondary,
                    )
                }
            }
        },
        colors = AppTextFieldDefaults.outlined(),
    )
}

/** First clipboard item as trimmed text, or null when there is nothing to paste. */
internal fun clipboardText(context: Context): String? =
    runCatching { context.getSystemService(ClipboardManager::class.java)?.primaryClip }
        .getOrNull()
        ?.takeIf { it.itemCount > 0 }
        ?.getItemAt(0)
        ?.coerceToText(context)
        ?.toString()
        ?.trim()
        ?.takeIf { it.isNotEmpty() }

/** Maps a [com.truckerload.data.remote.TelegramTokenActivator] failure to user text. */
internal fun telegramTokenErrorText(context: Context, error: Throwable): String = when (error.message) {
    "token_missing" -> context.getString(R.string.settings_telegram_token_missing)
    "token_invalid" -> context.getString(R.string.settings_telegram_invalid)
    "token_secure_storage" -> context.getString(R.string.settings_telegram_secure_storage_error)
    // Network / Telegram outage: the key may be fine, so do not call it invalid.
    else -> context.getString(R.string.settings_telegram_bot_unreachable)
}

/** Key-field save flow shared by onboarding and Settings: blank check, safe persist, readable errors. */
@Stable
internal class TelegramTokenSaveState(private val context: Context, private val scope: CoroutineScope) {
    var input by mutableStateOf("")
        private set
    var saving by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    fun edit(value: String) {
        input = value
        error = null
    }

    fun save(onSaved: () -> Unit) {
        val token = input.trim()
        if (saving) return
        if (token.isBlank()) {
            error = context.getString(R.string.settings_telegram_token_missing)
            return
        }
        scope.launch {
            saving = true
            error = null
            val result = TelegramTokenActivator.saveAndStart(context, token)
            saving = false
            result.fold(
                onSuccess = {
                    input = ""
                    onSaved()
                },
                onFailure = { err -> error = telegramTokenErrorText(context, err) },
            )
        }
    }
}

@Composable
internal fun rememberTelegramTokenSaveState(): TelegramTokenSaveState {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return remember(context, scope) { TelegramTokenSaveState(context, scope) }
}
