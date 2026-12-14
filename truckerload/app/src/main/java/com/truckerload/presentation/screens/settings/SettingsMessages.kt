package com.truckerload.presentation.screens.settings

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Shows a short message in the Settings snackbar. Replaces Toasts, which vanish after
 * two seconds and are not reliably read by TalkBack.
 */
internal val LocalSettingsMessage = staticCompositionLocalOf<(String) -> Unit> { {} }
