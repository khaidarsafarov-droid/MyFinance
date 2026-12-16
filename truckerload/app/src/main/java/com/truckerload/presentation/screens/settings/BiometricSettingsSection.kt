package com.truckerload.presentation.screens.settings

import android.content.Context
import android.content.res.Resources
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.presentation.auth.BiometricSession
import com.truckerload.presentation.auth.canOpenAppLock
import com.truckerload.presentation.auth.confirmAppLock
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.utils.findActivity
import com.truckerload.presentation.components.TlButton as Button

/**
 * Settings → Security: the app lock (fingerprint, face, or the phone PIN/pattern).
 * Matches iOS: the row is always shown; with no screen lock set up the switch explains what to do,
 * and turning the lock off never needs a prompt the phone can no longer show.
 */
@Composable
fun BiometricSettingsSection(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val showMessage = LocalSettingsMessage.current
    val viewModel: BiometricSettingsViewModel = hiltViewModel()
    val enabled by viewModel.enabled.collectAsStateWithLifecycle()
    // Draw the row at once (off while the store loads) so it doesn't pop in and shift the screen (4#18).
    val checked = enabled ?: false
    var unavailable by remember { mutableStateOf(false) }

    SettingsSwitchRow(
        icon = AppIcons.Fingerprint,
        title = stringResource(R.string.settings_app_lock_title),
        subtitle = stringResource(R.string.settings_app_lock_subtitle),
        checked = checked,
        onCheckedChange = { value ->
            if (enabled == null) return@SettingsSwitchRow
            if (!value && !canOpenAppLock(context)) {
                // Screen lock was removed while the app stayed open: there is nothing to prompt with (4#7).
                viewModel.setEnabled(false)
                return@SettingsSwitchRow
            }
            if (value && !canOpenAppLock(context)) {
                unavailable = true
                return@SettingsSwitchRow
            }
            promptAppLockChange(
                context = context,
                resources = resources,
                enabling = value,
                onConfirmed = {
                    if (value) BiometricSession.unlockedThisProcess = true
                    viewModel.setEnabled(value)
                },
                onError = showMessage,
            )
        },
        modifier = modifier,
    )
    if (unavailable) {
        AppLockUnavailableDialog(onDismiss = { unavailable = false })
    }
}

@Composable
private fun AppLockUnavailableDialog(onDismiss: () -> Unit) {
    val tc = LocalTruckColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_app_lock_unavailable_title), color = tc.TextPrimary) },
        text = { Text(stringResource(R.string.settings_app_lock_unavailable_message), color = tc.TextSecondary) },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text(stringResource(R.string.common_ok))
            }
        },
    )
}

private fun promptAppLockChange(
    context: Context,
    resources: Resources,
    enabling: Boolean,
    onConfirmed: () -> Unit,
    onError: (String) -> Unit,
) {
    val activity = context.findActivity() as? FragmentActivity
    if (activity == null) {
        onError(resources.getString(R.string.biometric_unlock_failed))
        return
    }
    confirmAppLock(
        activity = activity,
        title = resources.getString(
            if (enabling) R.string.biometric_unlock_title else R.string.settings_biometric_disable_title,
        ),
        subtitle = resources.getString(
            if (enabling) R.string.biometric_unlock_subtitle else R.string.settings_biometric_disable_subtitle,
        ),
        failed = resources.getString(R.string.biometric_unlock_failed),
        cancelled = resources.getString(R.string.biometric_unlock_cancelled),
        noScreenLock = resources.getString(R.string.biometric_unlock_no_screen_lock),
        onConfirmed = onConfirmed,
        onError = { message -> onError(message ?: resources.getString(R.string.biometric_unlock_failed)) },
    )
}
