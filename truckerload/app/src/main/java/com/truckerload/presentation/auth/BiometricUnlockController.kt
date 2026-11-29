@file:Suppress("ktlint")

package com.truckerload.presentation.auth

import android.content.Context
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/** What the unlock gate needs from a fingerprint or face prompt. Tests supply a fake. */
interface BiometricAuthenticator {
    fun isAvailable(): Boolean

    fun authenticate(callback: Callback)

    interface Callback {
        fun onSucceeded()

        fun onError(code: Int, message: CharSequence)

        fun onFailed()
    }
}

interface BiometricUnlockMessages {
    fun failed(): String

    fun cancelled(): String

    /** Neither fingerprint/face nor a phone PIN/pattern is set up, so no prompt can unlock. */
    fun noScreenLock(): String = failed()
}

/**
 * Authenticators the app lock accepts: fingerprint/face **or** the phone's PIN, pattern or
 * password, so a wet finger or a broken sensor never locks the driver out (audit G4-02).
 *
 * API 30+: BIOMETRIC_STRONG | BIOMETRIC_WEAK | DEVICE_CREDENTIAL.
 * API < 30: only BIOMETRIC_WEAK | DEVICE_CREDENTIAL is a supported pair — STRONG | DEVICE_CREDENTIAL
 * (and DEVICE_CREDENTIAL alone) throws IllegalArgumentException on API 28–29.
 */
fun unlockAuthenticators(sdkInt: Int = Build.VERSION.SDK_INT): Int = if (sdkInt >= Build.VERSION_CODES.R) {
    BiometricManager.Authenticators.BIOMETRIC_STRONG or
        BiometricManager.Authenticators.BIOMETRIC_WEAK or
        BiometricManager.Authenticators.DEVICE_CREDENTIAL
} else {
    BiometricManager.Authenticators.BIOMETRIC_WEAK or
        BiometricManager.Authenticators.DEVICE_CREDENTIAL
}

/** True when the app lock can actually be opened on this phone (biometrics or a PIN exist). */
fun canOpenAppLock(context: Context): Boolean {
    val status = BiometricManager.from(context).canAuthenticate(unlockAuthenticators())
    return status == BiometricManager.BIOMETRIC_SUCCESS
}

/**
 * Decides what each prompt outcome means. It unlocks only on an explicit success;
 * cancel, error, failed match, missing prompt and unavailable hardware all stay locked.
 */
class BiometricUnlockController(
    private val authenticator: BiometricAuthenticator?,
    private val messages: BiometricUnlockMessages,
    private val onUnlocked: () -> Unit,
    private val onError: (String?) -> Unit,
    private val onNoScreenLock: () -> Unit = {},
) {
    fun launch() {
        if (authenticator == null) {
            onError(messages.failed())
            return
        }
        if (!authenticator.isAvailable()) {
            // Stay locked, but let the gate offer a password sign-in instead of a dead end.
            onError(messages.noScreenLock())
            onNoScreenLock()
            return
        }
        authenticator.authenticate(
            object : BiometricAuthenticator.Callback {
                override fun onSucceeded() = onUnlocked()

                override fun onError(code: Int, message: CharSequence) {
                    val cancelled = code == BiometricPrompt.ERROR_USER_CANCELED ||
                        code == BiometricPrompt.ERROR_NEGATIVE_BUTTON
                    onError(if (cancelled) messages.cancelled() else message.toString())
                }

                override fun onFailed() = onError(messages.failed())
            },
        )
    }
}

@Suppress("LongParameterList")
fun confirmAppLock(
    activity: FragmentActivity,
    title: String,
    subtitle: String,
    failed: String,
    cancelled: String,
    noScreenLock: String,
    onConfirmed: () -> Unit,
    onError: (String?) -> Unit,
) {
    BiometricUnlockController(
        authenticator = AndroidBiometricAuthenticator(activity, title, subtitle),
        messages = object : BiometricUnlockMessages {
            override fun failed() = failed
            override fun cancelled() = cancelled
            override fun noScreenLock() = noScreenLock
        },
        onUnlocked = onConfirmed,
        onError = onError,
    ).launch()
}

internal class AndroidBiometricAuthenticator(
    private val activity: FragmentActivity,
    private val title: String,
    private val subtitle: String,
) : BiometricAuthenticator {
    private val context: Context get() = activity

    override fun isAvailable(): Boolean = canOpenAppLock(context)

    override fun authenticate(callback: BiometricAuthenticator.Callback) {
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(context),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    callback.onSucceeded()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    callback.onError(errorCode, errString)
                }

                override fun onAuthenticationFailed() = callback.onFailed()
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            // DEVICE_CREDENTIAL shows the phone's own PIN/pattern button; a negative button
            // together with it throws IllegalArgumentException, so none is set.
            .setAllowedAuthenticators(unlockAuthenticators())
            .build()
        prompt.authenticate(info)
    }
}
