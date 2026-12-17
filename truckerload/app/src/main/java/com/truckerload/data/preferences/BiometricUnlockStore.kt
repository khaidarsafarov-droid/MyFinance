package com.truckerload.data.preferences

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Opt-in fingerprint / face / phone-PIN App Lock, for email and local (on-device) accounts alike.
 * The biometric prompt only unlocks an already-persisted session — it never
 * replaces password verification for the first sign-in.
 */
class BiometricUnlockStore(context: Context) {
    private val prefs: SharedPreferences =
        SecurePreferences.open(context.applicationContext, PREFS_NAME)

    fun isEnabled(): Boolean = prefs.getBoolean(KEY_ENABLED, false)

    fun setEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_ENABLED, enabled) }
        changeCount.value = changeCount.value + 1
    }

    fun clear() {
        prefs.edit { clear() }
        changeCount.value = changeCount.value + 1
    }

    companion object {
        private val changeCount = MutableStateFlow(0)

        /** Bumps on every App Lock toggle so the running activity applies it without a restart. */
        val changes: StateFlow<Int> = changeCount.asStateFlow()

        private const val PREFS_NAME = "truckerload_biometric_unlock_enc"
        private const val KEY_ENABLED = "enabled"
    }
}
