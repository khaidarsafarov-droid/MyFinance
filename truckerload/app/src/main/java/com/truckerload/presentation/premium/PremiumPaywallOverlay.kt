package com.truckerload.presentation.premium

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.truckerload.domain.premium.PremiumFeature
import com.truckerload.presentation.motion.ReportOverlayDepth

/**
 * Full paywall over the current screen, for teasers and Premium moments. Closing it
 * returns to the same free flow; nothing is blocked.
 */
@Composable
fun PremiumPaywallOverlay(
    feature: PremiumFeature?,
    onDismiss: () -> Unit,
    @StringRes headline: Int? = null,
    @StringRes lead: Int? = null,
) {
    ReportOverlayDepth()
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        PaywallScreen(
            onBack = onDismiss,
            feature = feature,
            headline = headline,
            lead = lead,
            closeWhenSubscribed = true,
        )
    }
}
