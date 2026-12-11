package com.truckerload.presentation.screens.settings

import android.content.Context
import android.content.res.Resources
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.presentation.auth.BiometricSession
import com.truckerload.presentation.auth.canUseBiometricUnlock
import com.truckerload.presentation.auth.confirmAppLock
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.utils.findActivity

@Composable
fun BiometricSettingsSection(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val hardwareOk = remember { canUseBiometricUnlock(context) }
    if (!hardwareOk) return

    val viewModel: BiometricSettingsViewModel = hiltViewModel()
    val enabled by viewModel.enabled.collectAsStateWithLifecycle()
    val checked = enabled ?: return

    SettingsSwitchRow(
        icon = AppIcons.Fingerprint,
        title = stringResource(R.string.settings_biometric_unlock_label),
        subtitle = stringResource(R.string.settings_biometric_subtitle),
        checked = checked,
        onCheckedChange = { value ->
            promptAppLockChange(
                context = context,
                resources = resources,
                enabling = value,
                onConfirmed = {
                    if (value) BiometricSession.unlockedThisProcess = true
                    viewModel.setEnabled(value)
                },
            )
        },
        modifier = modifier,
    )
}

private fun promptAppLockChange(context: Context, resources: Resources, enabling: Boolean, onConfirmed: () -> Unit) {
    val activity = context.findActivity() as? FragmentActivity
    if (activity == null) {
        Toast.makeText(context, resources.getString(R.string.biometric_unlock_failed), Toast.LENGTH_SHORT).show()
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
        onError = { message ->
            Toast.makeText(
                context,
                message ?: resources.getString(R.string.biometric_unlock_failed),
                Toast.LENGTH_SHORT,
            ).show()
        },
    )
}
