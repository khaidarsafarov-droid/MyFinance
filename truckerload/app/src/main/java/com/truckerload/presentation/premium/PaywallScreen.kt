package com.truckerload.presentation.premium

import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.data.premium.PremiumAccess
import com.truckerload.domain.premium.PremiumFeature
import com.truckerload.domain.premium.PremiumOfferPrice
import com.truckerload.domain.premium.PremiumPlan
import com.truckerload.domain.premium.PremiumPlanQuote
import com.truckerload.presentation.components.TlButton
import com.truckerload.presentation.theme.LocalBrandPalette
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.utils.findActivity

@Composable
fun PremiumGate(
    feature: PremiumFeature,
    onBack: () -> Unit,
    blurTeaser: Boolean = false,
    content: @Composable () -> Unit,
) {
    val access = rememberPremiumAccess()
    val status by access.status.collectAsStateWithLifecycle()
    // -1 until the journal answers, so a driver with loads never sees the plain pane flash.
    val loads by rememberJournalLoadCount(initial = -1)
    when {
        status.allows(feature) -> content()

        // After the in-app trial: the driver's own numbers stay on screen, blurred and inert.
        // As on iOS, an empty journal has nothing to blur and gets the plain paywall.
        blurTeaser && loads != 0 -> PremiumBlurTeaser(feature = feature, onBack = onBack, content = content)

        else -> PaywallScreen(feature = feature, onBack = onBack)
    }
}

@Composable
fun rememberPremiumAccess(): PremiumAccess {
    val context = LocalContext.current
    return remember { PremiumAccess.get(context) }
}

/**
 * Contextual paywall: the headline and the first card follow [feature], the CTA stays pinned
 * above the navigation bar. [headline] and [lead] override the copy for a special moment
 * (the end of the free trial). Closing it always returns to the free app.
 */
@Composable
fun PaywallScreen(
    onBack: () -> Unit,
    feature: PremiumFeature? = null,
    @StringRes headline: Int? = null,
    @StringRes lead: Int? = null,
) {
    val tc = LocalTruckColors.current
    val brand = LocalBrandPalette.current
    val offer = rememberPremiumOffer()
    var plan by rememberPremiumPlan()
    val trialDaysLeft = rememberPremiumAccess().status.collectAsStateWithLifecycle().value.trialDaysLeft
    val page = if (com.truckerload.presentation.theme.LocalOledDarkEnabled.current) {
        com.truckerload.presentation.theme.SoftUiColors.BackgroundOled
    } else {
        brand.page
    }
    // The Midnight hero scrolls with the list so a short phone keeps room for the
    // benefits; only the purchase footer is pinned.
    androidx.compose.material3.Scaffold(
        containerColor = page,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = { PaywallFooter(offer = offer, plan = plan, background = page) },
    ) { padding ->
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .verticalScroll(rememberScrollState()),
    ) {
        com.truckerload.presentation.components.DashboardHero(
            title = stringResource(R.string.premium_title),
            showBack = true,
            onBack = onBack,
        ) {
            PaywallHeroCopy(headline ?: paywallHeadline(feature), offer, trialDaysLeft)
        }
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (lead != null) {
                Text(stringResource(lead), style = MaterialTheme.typography.bodyLarge, color = tc.TextPrimary)
            }
            PaywallBenefitsSection(feature)
            PremiumPlanPicker(quote = offer.quote, selected = plan, onSelect = { plan = it })
            TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.common_back))
            }
        }
    }
    }
}

@Composable
private fun PaywallHeroCopy(@StringRes headline: Int, offer: PremiumOfferUiState, trialDaysLeft: Int) {
    val brand = LocalBrandPalette.current
    Column(
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        Text(
            stringResource(headline),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = brand.heroText,
        )
        Text(
            stringResource(R.string.paywall_subheadline),
            style = MaterialTheme.typography.bodyMedium,
            color = brand.heroTextMuted,
        )
        PaywallPricePill(offer)
        PremiumTrialBadge(trialDaysLeft)
    }
}

/** Pinned under the list: the CTA is always in thumb reach, with the honest Play terms. */
@Composable
private fun PaywallFooter(offer: PremiumOfferUiState, plan: PremiumPlan, background: Color) {
    val brand = LocalBrandPalette.current
    val access = rememberPremiumAccess()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(background)
            .drawBehind { drawLine(brand.cardBorder, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }
            // Union avoids stacking the nav bar and keyboard insets when the keyboard is open.
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PremiumPurchaseButton(modifier = Modifier.fillMaxWidth(), offer = offer, plan = plan)
        Text(
            premiumTermsText(plan),
            style = MaterialTheme.typography.labelSmall,
            color = brand.textSecondary,
        )
        TextButton(onClick = { access.refresh() }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.premium_restore))
        }
    }
}

/** Short line about the screen the driver came from; the default sells the whole plan. */
@StringRes
internal fun paywallHeadline(feature: PremiumFeature?): Int = when (feature) {
    null -> R.string.paywall_headline_default
    PremiumFeature.TELEGRAM -> R.string.paywall_headline_telegram
    PremiumFeature.ANALYTICS -> R.string.paywall_headline_analytics
    PremiumFeature.WEEKLY_GOAL -> R.string.paywall_headline_goal
    PremiumFeature.MAP -> R.string.paywall_headline_map
    PremiumFeature.TAX -> R.string.paywall_headline_tax
    PremiumFeature.SCANNER -> R.string.paywall_headline_scanner
    PremiumFeature.CAMERA -> R.string.paywall_headline_camera
    PremiumFeature.EXPORT -> R.string.paywall_headline_export
}

@Composable
fun PremiumSettingsBanner() {
    val tc = LocalTruckColors.current
    val access = rememberPremiumAccess()
    val status by access.status.collectAsStateWithLifecycle()
    val label = if (status.subscribed) {
        stringResource(R.string.premium_active)
    } else {
        stringResource(R.string.premium_play_trial)
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.premium_title), style = MaterialTheme.typography.titleMedium, color = tc.TextPrimary)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = tc.TextSecondary)
        PremiumTrialBadge(status.trialDaysLeft)
        Text(stringResource(R.string.premium_body), style = MaterialTheme.typography.bodySmall, color = tc.TextSecondary)
        if (status.subscribed) {
            ManageSubscriptionButton()
        } else {
            Text(
                stringResource(R.string.premium_terms),
                style = MaterialTheme.typography.bodySmall,
                color = tc.TextSecondary,
            )
            TextButton(onClick = { access.refresh() }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.premium_restore))
            }
            PremiumPurchaseButton(modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun PremiumLockedCard(feature: PremiumFeature) {
    val tc = LocalTruckColors.current
    var open by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Text(
            stringResource(feature.lockedMessage()),
            style = MaterialTheme.typography.bodyMedium,
            color = tc.TextSecondary,
        )
        TlButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.premium_subscribe))
        }
    }
    if (open) {
        PremiumPaywallOverlay(feature = feature, onDismiss = { open = false })
    }
}

@Composable
internal fun PremiumPurchaseButton(
    modifier: Modifier = Modifier,
    filled: Boolean = true,
    offer: PremiumOfferUiState = rememberPremiumOffer(),
    plan: PremiumPlan = PremiumPlan.MONTHLY,
    label: String? = null,
    onFinished: (String?) -> Unit = {},
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val access = rememberPremiumAccess()
    var buying by remember { mutableStateOf(false) }
    // A yearly choice only counts when Play actually returned the yearly base plan.
    val buyPlan = if (offer.quote?.plan(plan) != null) plan else PremiumPlan.MONTHLY
    val text = label ?: subscribeLabel(offer, buyPlan)
    fun startPurchase() {
        val activity = context.findActivity() ?: return
        buying = true
        access.purchase(activity, buyPlan) { error ->
            buying = false
            if (error != null) {
                Toast.makeText(
                    context,
                    resources.getString(R.string.premium_purchase_unavailable),
                    Toast.LENGTH_LONG,
                ).show()
            }
            onFinished(error)
        }
    }
    if (filled) {
        TlButton(onClick = ::startPurchase, enabled = !buying, modifier = modifier) { Text(text) }
    } else {
        TextButton(onClick = ::startPurchase, enabled = !buying, modifier = modifier) { Text(text) }
    }
}

@Composable
private fun ManageSubscriptionButton() {
    val context = LocalContext.current
    val access = rememberPremiumAccess()
    TextButton(
        onClick = {
            val activity = context.findActivity() ?: return@TextButton
            access.openSubscriptionManagement(activity)
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.premium_manage))
    }
}

@Composable
private fun subscribeLabel(offer: PremiumOfferUiState, plan: PremiumPlan): String {
    if (!offer.loaded) return stringResource(R.string.premium_price_loading)
    val planQuote = offer.quote?.plan(plan)
    if (plan == PremiumPlan.YEARLY && planQuote != null) return yearlyLabel(planQuote)
    val price = offer.price
    val freeMonth = offer.quote?.includesFreeMonth == true
    val otherTrial = if (freeMonth) null else trialLabel(planQuote?.freeTrialPeriod)
    return when {
        price != null && freeMonth -> stringResource(R.string.premium_subscribe_price, price)
        price != null && otherTrial != null -> stringResource(R.string.premium_subscribe_trial_month, otherTrial, price)
        price != null -> stringResource(R.string.premium_subscribe_paid, price)
        else -> stringResource(R.string.premium_subscribe)
    }
}

@Composable
private fun yearlyLabel(quote: PremiumPlanQuote): String {
    val price = PremiumOfferPrice.fromPlay(quote.formattedPrice) ?: return stringResource(R.string.premium_subscribe)
    val trial = trialLabel(quote.freeTrialPeriod)
    return if (trial != null) {
        stringResource(R.string.premium_subscribe_trial_year, trial, price)
    } else {
        stringResource(R.string.premium_subscribe_paid_year, price)
    }
}

/** Renewal terms for the plan on the button. */
@Composable
internal fun premiumTermsText(plan: PremiumPlan): String =
    stringResource(if (plan == PremiumPlan.YEARLY) R.string.premium_terms_yearly else R.string.premium_terms)

private fun PremiumFeature.lockedMessage(): Int = when (this) {
    PremiumFeature.TELEGRAM -> R.string.premium_locked_telegram
    PremiumFeature.ANALYTICS -> R.string.premium_locked_analytics
    PremiumFeature.WEEKLY_GOAL -> R.string.premium_locked_goal
    PremiumFeature.MAP -> R.string.premium_locked_map
    PremiumFeature.TAX -> R.string.premium_locked_tax
    PremiumFeature.SCANNER -> R.string.premium_locked_scanner
    PremiumFeature.CAMERA -> R.string.premium_locked_camera
    PremiumFeature.EXPORT -> R.string.premium_locked_export
}
