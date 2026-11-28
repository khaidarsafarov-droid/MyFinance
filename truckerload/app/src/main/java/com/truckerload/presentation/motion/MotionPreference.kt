package com.truckerload.presentation.motion

import androidx.compose.runtime.Composable
import com.truckerload.presentation.theme.LocalReduceMotion

/**
 * True when neither the in-app preference nor the system animator scale
 * has reduced motion. [LocalReduceMotion] already combines both via [TruckerLoadTheme].
 */
@Composable
fun rememberMotionEnabled(): Boolean = !LocalReduceMotion.current

internal const val SAVE_CONFIRM_HOLD_MS = 380L
