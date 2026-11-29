package com.truckerload.presentation.auth

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.truckerload.R
import com.truckerload.data.preferences.BiometricUnlockStore
import com.truckerload.presentation.components.TlButton as Button
import com.truckerload.presentation.components.TlTextButton as TextButton
import com.truckerload.presentation.theme.BentoGlassTheme
import com.truckerload.presentation.theme.LocalTruckColors

fun canUseBiometricUnlock(context: Context): Boolean {
    val manager = BiometricManager.from(context)
    val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
        BiometricManager.Authenticators.BIOMETRIC_WEAK
    return manager.canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
}

/**
 * Process-scoped unlock gate for email accounts with biometric enabled.
 * Survives composition; resets on process death (user must unlock again).
 */
object BiometricSession {
    @Volatile
    var unlockedThisProcess: Boolean = false
}

@Composable
fun BiometricUnlockGate(
    enabled: Boolean,
    onSignInWithPassword: () -> Unit = {},
    content: @Composable () -> Unit,
) {
    var unlocked by remember { mutableStateOf(BiometricSession.unlockedThisProcess) }
    if (!enabled || unlocked) {
        content()
        return
    }
    val context = LocalContext.current
    val resources = LocalResources.current
    var error by remember { mutableStateOf<String?>(null) }
    var noScreenLock by remember { mutableStateOf(false) }
    val activity = context as? FragmentActivity

    val controller = remember(activity) {
        BiometricUnlockController(
            authenticator = activity?.let {
                AndroidBiometricAuthenticator(
                    activity = it,
                    title = resources.getString(R.string.biometric_unlock_title),
                    subtitle = resources.getString(R.string.biometric_unlock_subtitle),
                )
            },
            messages = object : BiometricUnlockMessages {
                override fun failed() = context.getString(R.string.biometric_unlock_failed)

                override fun cancelled() = context.getString(R.string.biometric_unlock_cancelled)

                override fun noScreenLock() = context.getString(R.string.biometric_unlock_no_screen_lock)
            },
            onUnlocked = {
                BiometricSession.unlockedThisProcess = true
                unlocked = true
                error = null
                noScreenLock = false
            },
            onError = { error = it },
            onNoScreenLock = { noScreenLock = true },
        )
    }

    fun launchPrompt() {
        noScreenLock = false
        controller.launch()
    }

    LaunchedEffect(Unit) { launchPrompt() }

    BiometricLockedScreen(
        error = error,
        showPasswordSignIn = noScreenLock,
        onRetry = { launchPrompt() },
        onSignInWithPassword = onSignInWithPassword,
    )
}

@Composable
internal fun BiometricLockedScreen(
    error: String?,
    showPasswordSignIn: Boolean,
    onRetry: () -> Unit,
    onSignInWithPassword: () -> Unit,
) {
    val tc = LocalTruckColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BentoGlassTheme.ScreenBackground),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(24.dp),
        ) {
            Text(
                text = stringResource(R.string.biometric_unlock_title),
                style = MaterialTheme.typography.titleLarge,
                color = tc.TextPrimary,
            )
            Text(
                text = stringResource(R.string.biometric_unlock_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = tc.TextSecondary,
            )
            error?.let {
                Text(text = it, color = tc.AccentExpense, style = MaterialTheme.typography.bodySmall)
            }
            Button(onClick = onRetry) {
                Text(stringResource(R.string.biometric_unlock_retry))
            }
            if (showPasswordSignIn) {
                // Escape when the phone has neither biometrics nor a PIN: sign in again with the
                // email password (the account's real secret) instead of a permanent lockout.
                TextButton(onClick = onSignInWithPassword) {
                    Text(stringResource(R.string.biometric_unlock_sign_in_password))
                }
            }
            // FIX: skip must not unlock — that bypassed biometric for anyone with the phone
        }
    }
}
