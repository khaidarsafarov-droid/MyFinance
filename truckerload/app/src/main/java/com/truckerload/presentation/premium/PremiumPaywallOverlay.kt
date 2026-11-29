package com.truckerload.presentation.premium

import androidx.compose.runtime.Composable
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.truckerload.domain.premium.PremiumFeature

/**
 * Full paywall over the current screen, for teasers on free screens (camera stamp,
 * PDF report, goal pace). Closing it returns to the same free flow; nothing is blocked.
 */
@Composable
fun PremiumPaywallOverlay(feature: PremiumFeature, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        PaywallScreen(onBack = onDismiss, feature = feature)
    }
}
