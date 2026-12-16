package com.truckerload.presentation.screens.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.domain.premium.PremiumOfferQuote
import com.truckerload.presentation.premium.PremiumPaywallOverlay
import com.truckerload.presentation.premium.rememberPremiumAccess
import com.truckerload.presentation.premium.rememberPremiumRestore
import com.truckerload.utils.findActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

private const val OFFER_TIMEOUT_MS = 15_000L

@Composable
internal fun SettingsPremiumHeroHost(showBack: Boolean, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val access = rememberPremiumAccess()
    val restore = rememberPremiumRestore()
    val subscribed by access.isSubscribed.collectAsStateWithLifecycle()
    val renews by access.autoRenews.collectAsStateWithLifecycle()
    var loaded by remember { mutableStateOf(false) }
    var quote by remember { mutableStateOf<PremiumOfferQuote?>(null) }
    var paywallOpen by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(access, attempt) {
        loaded = false
        // Play Billing can stay silent at a truck stop with no signal. Stop waiting after
        // OFFER_TIMEOUT_MS so the hero shows "price unavailable" with a retry, not endless loading.
        val loadedOffer = runCatching { withTimeoutOrNull(OFFER_TIMEOUT_MS) { access.loadOffer() } }
        val error = loadedOffer.exceptionOrNull()
        if (error is CancellationException) throw error
        quote = loadedOffer.getOrNull()
        loaded = true
    }
    val model = SettingsPremiumState.hero(subscribed, loaded, quote, renews)
    SettingsPremiumHero(
        model = model,
        showBack = showBack,
        onBack = onBack,
        purchasing = false,
        onManage = {
            val activity = context.findActivity() ?: return@SettingsPremiumHero
            access.openSubscriptionManagement(activity)
        },
        onPurchase = { paywallOpen = true },
        onRestore = restore::restore,
        onRetry = { attempt += 1 },
        modifier = modifier,
        footer = {
            TrialEndReminderBanner(
                onManage = {
                    val activity = context.findActivity() ?: return@TrialEndReminderBanner
                    access.openSubscriptionManagement(activity)
                },
            )
        },
    )
    if (paywallOpen) {
        PremiumPaywallOverlay(feature = null, onDismiss = { paywallOpen = false })
    }
}
