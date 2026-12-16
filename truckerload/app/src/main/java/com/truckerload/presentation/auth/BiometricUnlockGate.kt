package com.truckerload.presentation.auth

import android.content.Context
import android.content.ContextWrapper
import androidx.biometric.BiometricManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.truckerload.R
import com.truckerload.data.preferences.AuthProvider
import com.truckerload.data.preferences.AuthStore
import com.truckerload.data.preferences.BiometricUnlockStore
import com.truckerload.presentation.components.AppBrandLogo
import com.truckerload.presentation.theme.BentoGlassTheme
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.theme.TruckColorPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import com.truckerload.presentation.components.TlButton as Button
import com.truckerload.presentation.components.TlTextButton as TextButton

fun canUseBiometricUnlock(context: Context): Boolean {
    val manager = BiometricManager.from(context)
    val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
        BiometricManager.Authenticators.BIOMETRIC_WEAK
    return manager.canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
}

/**
 * Process-scoped unlock flag. Resets when the process dies.
 *
 * iOS must match [BiometricUnlockGate]: a local-only account has no password fallback, and
 * removing the device PIN, pattern, password, or biometrics turns app lock off.
 */
object BiometricSession {
    /** Same grace as iOS: a quick trip to a file picker or share sheet does not relock. */
    const val RELOCK_GRACE_MILLIS: Long = 2 * 60 * 1000L

    @Volatile
    var unlockedThisProcess: Boolean = false

    @Volatile
    private var backgroundedAt: Long = 0L

    private val relockCount = MutableStateFlow(0)

    /** Bumps every time the app relocks after sitting in the background; the gate re-reads its state. */
    val relocks: StateFlow<Int> = relockCount.asStateFlow()

    fun onBackground(nowMillis: Long) {
        backgroundedAt = nowMillis
    }

    fun onForeground(nowMillis: Long) {
        val since = backgroundedAt
        backgroundedAt = 0L
        if (unlockedThisProcess && shouldRelock(since, nowMillis)) {
            unlockedThisProcess = false
            relockCount.value = relockCount.value + 1
        }
    }

    internal fun shouldRelock(backgroundedAtMillis: Long, nowMillis: Long): Boolean =
        backgroundedAtMillis > 0L && nowMillis - backgroundedAtMillis >= RELOCK_GRACE_MILLIS
}

/**
 * Walks [ContextWrapper] layers until the host [FragmentActivity].
 *
 * `LocalContext.current as? FragmentActivity` is null when Hilt or a theme wraps the activity,
 * and the biometric prompt then never opens.
 */
internal tailrec fun Context.findActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this

    is ContextWrapper -> {
        val base = baseContext
        if (base === this) null else base.findActivity()
    }

    else -> null
}

/** Email accounts can sign in again. Local-only has no password, so the button must not appear. */
internal fun allowsPasswordFallback(provider: AuthProvider): Boolean = provider == AuthProvider.EMAIL

/**
 * True when this phone can no longer satisfy app lock.
 * A temporary sensor outage is not this case: that must keep the lock and offer Retry.
 */
internal fun shouldClearAppLock(status: Int): Boolean = status == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED ||
    status == BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE

/**
 * App lock in front of the journal.
 *
 * Local-only has no password. The "Sign in with password" control is hidden for that account:
 * the old default was an empty lambda, and tapping it locked the driver out of the journal.
 *
 * If the device no longer has a PIN, pattern, password, or biometrics, app lock turns off and
 * the journal opens. iOS must match: local-only has no password fallback; removing device
 * credentials turns app lock off.
 */
@Composable
fun BiometricUnlockGate(enabled: Boolean, onSignInWithPassword: (() -> Unit)? = null, body: @Composable () -> Unit) {
    val relock by BiometricSession.relocks.collectAsState()
    var unlocked by remember(relock) { mutableStateOf(BiometricSession.unlockedThisProcess) }
    val context = LocalContext.current
    val provider = remember(context) { AuthStore(context).authProvider() }
    var released by remember(context) { mutableStateOf(shouldClearAppLock(credentialStatus(context))) }
    if (released && enabled && !unlocked) {
        LaunchedEffect(Unit) { disableAppLock(context) }
    }
    if (!enabled || unlocked || released) {
        body()
        return
    }
    LockedGate(
        context = context,
        allowPassword = allowsPasswordFallback(provider) && onSignInWithPassword != null,
        hooks = LockHooks(
            onSignIn = { onSignInWithPassword?.invoke() },
            onReleased = { released = true },
            onUnlocked = {
                BiometricSession.unlockedThisProcess = true
                unlocked = true
            },
        ),
    )
}

internal suspend fun disableAppLock(context: Context) {
    withContext(Dispatchers.IO) {
        BiometricUnlockStore(context.applicationContext).setEnabled(false)
    }
    BiometricSession.unlockedThisProcess = true
}

private data class LockHooks(val onSignIn: () -> Unit, val onReleased: () -> Unit, val onUnlocked: () -> Unit)

@Composable
private fun LockedGate(context: Context, allowPassword: Boolean, hooks: LockHooks) {
    var error by remember { mutableStateOf<String?>(null) }
    var noScreenLock by remember { mutableStateOf(false) }
    val activity = remember(context) { context.findActivity() }
    val controller = remember(activity) {
        unlockController(
            context = context,
            activity = activity,
            onUnlocked = hooks.onUnlocked,
            onError = { error = it },
            onNoScreenLock = {
                if (shouldClearAppLock(credentialStatus(context))) {
                    hooks.onReleased()
                } else {
                    noScreenLock = true
                }
            },
        )
    }
    LaunchedEffect(controller) { controller.launch() }
    BiometricLockedScreen(
        error = error,
        showSignIn = noScreenLock && allowPassword,
        onRetry = controller::launch,
        onSignIn = hooks.onSignIn,
    )
}

private fun unlockController(
    context: Context,
    activity: FragmentActivity?,
    onUnlocked: () -> Unit,
    onError: (String?) -> Unit,
    onNoScreenLock: () -> Unit,
): BiometricUnlockController {
    val title = context.getString(R.string.biometric_unlock_title)
    val subtitle = context.getString(R.string.biometric_unlock_subtitle)
    return BiometricUnlockController(
        authenticator = activity?.let {
            AndroidBiometricAuthenticator(activity = it, title = title, subtitle = subtitle)
        },
        messages = gateMessages(context),
        onUnlocked = onUnlocked,
        onError = onError,
        onNoScreenLock = onNoScreenLock,
    )
}

private fun credentialStatus(context: Context) = BiometricManager.from(context).canAuthenticate(unlockAuthenticators())

private fun gateMessages(context: Context): BiometricUnlockMessages = object : BiometricUnlockMessages {
    override fun failed() = context.getString(R.string.biometric_unlock_failed)

    override fun cancelled() = context.getString(R.string.biometric_unlock_cancelled)

    override fun noScreenLock() = context.getString(R.string.biometric_unlock_no_screen_lock)
}

@Composable
internal fun BiometricLockedScreen(error: String?, showSignIn: Boolean, onRetry: () -> Unit, onSignIn: () -> Unit) {
    val tc = LocalTruckColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BentoGlassTheme.ScreenBackground),
        contentAlignment = Alignment.Center,
    ) {
        LockedCopy(error = error, show = showSignIn, retry = onRetry, signIn = onSignIn, tc = tc)
    }
}

@Composable
private fun LockedCopy(error: String?, show: Boolean, retry: () -> Unit, signIn: () -> Unit, tc: TruckColorPalette) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(space = 16.dp),
        modifier = Modifier.padding(all = 24.dp),
    ) {
        AppBrandLogo(size = 72.dp)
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
        // GB-137 area 3 #14: full-width 56dp button; "Try again" only after a failed attempt.
        Button(onClick = retry, modifier = Modifier.fillMaxWidth().height(56.dp)) {
            val label = if (error == null) R.string.biometric_unlock_action else R.string.biometric_unlock_retry
            Text(stringResource(label))
        }
        if (show) {
            TextButton(onClick = signIn) {
                Text(stringResource(R.string.biometric_unlock_sign_in_password))
            }
        }
    }
}
