package com.truckerload.presentation.auth

import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.truckerload.presentation.theme.TruckerLoadTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Audit G4-02 (critical #4): the app lock accepts the phone PIN and never dead-ends. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp")
class AppLockFallbackTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun authenticators_api30PlusAllowBiometricsOrPin() {
        val flags = unlockAuthenticators(sdkInt = 30)
        assertEquals(BIOMETRIC_STRONG or BIOMETRIC_WEAK or DEVICE_CREDENTIAL, flags)
        assertEquals(flags, unlockAuthenticators(sdkInt = 34))
    }

    @Test
    fun authenticators_beforeApi30UseOnlyTheSupportedWeakPlusPinPair() {
        listOf(23, 28, 29).forEach { sdk ->
            val flags = unlockAuthenticators(sdkInt = sdk)
            assertEquals("sdk $sdk", BIOMETRIC_WEAK or DEVICE_CREDENTIAL, flags)
            // STRONG | DEVICE_CREDENTIAL throws IllegalArgumentException on API 28–29.
            assertTrue("sdk $sdk", flags != (BIOMETRIC_STRONG or DEVICE_CREDENTIAL))
        }
    }

    @Test
    fun noScreenLock_staysLocked_andAsksForPasswordSignIn() {
        var noLock = 0
        var unlocks = 0
        val errors = mutableListOf<String?>()
        val fake = object : BiometricAuthenticator {
            override fun isAvailable() = false
            override fun authenticate(callback: BiometricAuthenticator.Callback) = error("must not prompt")
        }
        BiometricUnlockController(
            authenticator = fake,
            messages = object : BiometricUnlockMessages {
                override fun failed() = "failed"
                override fun cancelled() = "cancelled"
                override fun noScreenLock() = "no lock"
            },
            onUnlocked = { unlocks++ },
            onError = { errors += it },
            onNoScreenLock = { noLock++ },
        ).launch()
        assertEquals(listOf<String?>("no lock"), errors)
        assertEquals(1, noLock)
        assertEquals(0, unlocks)
    }

    @Test
    fun lockedScreen_showsPasswordEscapeOnlyWhenNoScreenLock() {
        var signIns = 0
        composeRule.setContent {
            TruckerLoadTheme(darkTheme = true, dynamicColor = false, reduceMotion = true) {
                BiometricLockedScreen(
                    error = "Screen lock is off",
                    showPasswordSignIn = true,
                    onRetry = {},
                    onSignInWithPassword = { signIns++ },
                )
            }
        }
        composeRule.onNodeWithText("Try again").assertIsDisplayed()
        composeRule.onNodeWithText("Sign in with password").assertIsDisplayed().performClick()
        assertEquals(1, signIns)
    }
}
