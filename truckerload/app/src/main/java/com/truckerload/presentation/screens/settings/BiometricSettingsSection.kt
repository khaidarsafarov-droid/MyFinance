package com.truckerload.presentation.screens.settings

import android.widget.Toast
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
import com.truckerload.R
import com.truckerload.data.preferences.AuthProvider
import com.truckerload.data.preferences.BiometricUnlockStore
import com.truckerload.presentation.auth.BiometricSession
import com.truckerload.presentation.auth.canUseBiometricUnlock
import com.truckerload.presentation.auth.confirmAppLock
import com.truckerload.presentation.di.AccountSessionViewModel
import com.truckerload.presentation.icons.AppIcons

@Composable
fun BiometricSettingsSection(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val account: AccountSessionViewModel = hiltViewModel()
    val emailAccount = account.authProvider() == AuthProvider.EMAIL
    val hardwareOk = remember { canUseBiometricUnlock(context) }
    if (!emailAccount || !hardwareOk) return

    val biometricStore = remember { BiometricUnlockStore(context) }
    var enabled by remember { mutableStateOf(biometricStore.isEnabled()) }

    SettingsSwitchRow(
        icon = AppIcons.Fingerprint,
        title = stringResource(R.string.settings_biometric_unlock_label),
        subtitle = stringResource(R.string.settings_biometric_subtitle),
        checked = enabled,
        onCheckedChange = { value ->
            if (!value) {
                enabled = false
                biometricStore.setEnabled(false)
                return@SettingsSwitchRow
            }
            val activity = context as? FragmentActivity
            if (activity == null) {
                Toast.makeText(
                    context,
                    resources.getString(R.string.biometric_unlock_failed),
                    Toast.LENGTH_SHORT,
                ).show()
                return@SettingsSwitchRow
            }
            confirmAppLock(
                activity = activity,
                title = resources.getString(R.string.biometric_unlock_title),
                subtitle = resources.getString(R.string.biometric_unlock_subtitle),
                failed = resources.getString(R.string.biometric_unlock_failed),
                cancelled = resources.getString(R.string.biometric_unlock_cancelled),
                noScreenLock = resources.getString(R.string.biometric_unlock_no_screen_lock),
                onConfirmed = {
                    BiometricSession.unlockedThisProcess = true
                    biometricStore.setEnabled(true)
                    enabled = true
                },
                onError = { message ->
                    enabled = false
                    Toast.makeText(
                        context,
                        message ?: resources.getString(R.string.biometric_unlock_failed),
                        Toast.LENGTH_SHORT,
                    ).show()
                },
            )
        },
        modifier = modifier,
    )
}
