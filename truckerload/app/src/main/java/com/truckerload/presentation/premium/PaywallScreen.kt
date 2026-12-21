package com.truckerload.presentation.premium

import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.data.premium.PremiumAccess
import com.truckerload.domain.premium.PaywallCopy
import com.truckerload.domain.premium.PaywallCta
import com.truckerload.domain.premium.PaywallLegal
import com.truckerload.domain.premium.PaywallPlanMath
import com.truckerload.domain.premium.PaywallSubhead
import com.truckerload.domain.premium.PaywallTimeline
import com.truckerload.domain.premium.PaywallTimelinePlanner
import com.truckerload.domain.premium.PremiumFeature
import com.truckerload.domain.premium.PremiumOfferQuote
import com.truckerload.domain.premium.PremiumPlan
import com.truckerload.domain.premium.PremiumPlanQuote
import com.truckerload.domain.premium.PremiumPurchaseNotice
import com.truckerload.domain.premium.TrialPeriod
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
    val ready by access.readyState.collectAsStateWithLifecycle()
    when {
        status.allows(feature) -> content()

        // GB-137 area 6 #1: the cached subscription is read off the main thread; until then show
        // nothing rather than flashing the paywall at a paying driver.
        !ready -> Box(modifier = Modifier.fillMaxSize())

        // Locked Premium with a journal: the driver's own numbers stay on screen, blurred and inert.
        // An empty journal has nothing to blur and gets the plain paywall.
        blurTeaser && loads != 0 -> PremiumBlurTeaser(feature, loads = loads, onBack = onBack, content = content)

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
    previewQuote: PremiumOfferQuote? = null,
    closeWhenSubscribed: Boolean = false,
) {
    val tc = LocalTruckColors.current
    val brand = LocalBrandPalette.current
    val subscribed by rememberPremiumAccess().isSubscribed.collectAsStateWithLifecycle()
    // launchBillingFlow returns when the Play sheet opens. Close only after Play says subscribed.
    LaunchedEffect(closeWhenSubscribed, subscribed) {
        if (closeWhenSubscribed && subscribed) onBack()
    }
    val offer = previewQuote?.asOfferState() ?: rememberPremiumOffer()
    var plan by rememberPremiumPlan()
    val effective = PaywallCopy.effectivePlan(plan, offer.quote)
    val planQuote = offer.quote?.plan(effective)
    val timeline = if (offer.loaded) PaywallTimelinePlanner.fromPeriod(planQuote?.freeTrialPeriod) else null
    val full = feature == null && headline == null
    val zeroPrice = PaywallPlanMath.zero(planQuote, LocalLocale.current.platformLocale)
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
        bottomBar = { PaywallFooter(offer = offer, plan = effective, background = page) },
    ) { padding ->
        PaywallScroll(
            padding = padding,
            onBack = onBack,
            feature = feature,
            headline = headline,
            lead = lead,
            full = full,
            offer = offer,
            planQuote = planQuote,
            timeline = timeline,
            zeroPrice = zeroPrice,
            selected = effective,
            onSelect = { plan = it },
            textColor = tc.TextPrimary,
            mutedColor = tc.TextSecondary,
        )
    }
}

@Composable
private fun PaywallScroll(
    padding: androidx.compose.foundation.layout.PaddingValues,
    onBack: () -> Unit,
    feature: PremiumFeature?,
    @StringRes headline: Int?,
    @StringRes lead: Int?,
    full: Boolean,
    offer: PremiumOfferUiState,
    planQuote: PremiumPlanQuote?,
    timeline: PaywallTimeline?,
    zeroPrice: String?,
    selected: PremiumPlan,
    onSelect: (PremiumPlan) -> Unit,
    textColor: androidx.compose.ui.graphics.Color,
    mutedColor: androidx.compose.ui.graphics.Color,
) {
    // Wide tablets: the paywall stays in a centered column instead of stretching to 1280 dp (8#8).
    Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = PaywallMaxWidth)
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            com.truckerload.presentation.components.DashboardHero(
                title = stringResource(R.string.premium_title),
                showBack = true,
                onBack = onBack,
            ) {
                PaywallHeroCopy(headline, full, offer, planQuote, timeline)
            }
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (lead != null) {
                    Text(stringResource(lead), style = MaterialTheme.typography.bodyLarge, color = textColor)
                }
                if (full && timeline != null) PaywallTimelineBlock(timeline, zeroPrice)
                // Benefits show on every paywall, even while the price loads or fails (6#6).
                PaywallBullets(feature)
                if (full) {
                    Text(
                        stringResource(R.string.paywall_privacy_line),
                        style = MaterialTheme.typography.labelSmall,
                        color = mutedColor,
                    )
                }
                // The header arrow is the only way back; no second "Back" in the scroll (6#9).
                PremiumPlanPicker(quote = offer.quote, selected = selected, onSelect = onSelect)
            }
        }
    }
}

@Composable
private fun PremiumOfferQuote.asOfferState(): PremiumOfferUiState {
    val source = this
    return remember(source) {
        PremiumOfferUiState().apply {
            quote = source
            loaded = true
        }
    }
}

@Composable
private fun PaywallHeroCopy(
    @StringRes headline: Int?,
    full: Boolean,
    offer: PremiumOfferUiState,
    planQuote: PremiumPlanQuote?,
    timeline: PaywallTimeline?,
) {
    val brand = LocalBrandPalette.current
    val title = when {
        headline != null -> stringResource(headline)
        full && PaywallCopy.trialHeadline(offer.loaded, timeline) -> stringResource(R.string.paywall_headline_full)
        full -> stringResource(R.string.paywall_headline_full_paid)
        else -> stringResource(R.string.paywall_headline_short)
    }
    val subhead = if (full) fullSubhead(offer.loaded, timeline) else null
    val price = planQuote?.let { PaywallPlanMath.charged(it, LocalLocale.current.platformLocale) }
    Column(
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = brand.heroText,
        )
        if (subhead != null) {
            Text(subhead, style = MaterialTheme.typography.bodyMedium, color = brand.heroTextMuted)
        }
        PaywallPricePill(offer, planQuote?.plan, planQuote?.freeTrialPeriod, price)
    }
}

@Composable
private fun fullSubhead(loaded: Boolean, timeline: PaywallTimeline?): String? =
    when (PaywallCopy.subhead(loaded, timeline)) {
    PaywallSubhead.HIDDEN -> null
    PaywallSubhead.TWO_WEEKS -> stringResource(R.string.paywall_subhead_two_weeks)
    PaywallSubhead.ONE_WEEK -> stringResource(R.string.paywall_subhead_one_week)
    PaywallSubhead.DAYS -> stringResource(R.string.paywall_subhead_days, timeline?.trialDays ?: 0)
    PaywallSubhead.PAID -> stringResource(R.string.paywall_subhead_paid)
}

/** Pinned under the list: the CTA is always in thumb reach, with the honest Play terms. */
@Composable
private fun PaywallFooter(offer: PremiumOfferUiState, plan: PremiumPlan, background: Color) {
    val brand = LocalBrandPalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(background)
            .drawBehind { drawLine(brand.cardBorder, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) },
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = PaywallMaxWidth)
                .fillMaxWidth()
                // Union avoids stacking the nav bar and keyboard insets when the keyboard is open.
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (offer.failed) {
                PaywallPriceRetry(onRetry = offer::retry)
            } else {
                PremiumPurchaseButton(modifier = Modifier.fillMaxWidth(), offer = offer, plan = plan)
            }
            Text(
                premiumTermsText(plan, offer),
                style = MaterialTheme.typography.labelSmall,
                color = brand.textSecondary,
            )
            PaywallLegalLinks()
            PremiumRestoreButton()
        }
    }
}

/** Max width of the paywall column on wide tablets (8#8). */
private val PaywallMaxWidth = 600.dp

/** Price failed or timed out: say so and offer one tap to ask Play again (6#8). */
@Composable
private fun PaywallPriceRetry(onRetry: () -> Unit) {
    Text(
        text = stringResource(R.string.settings_premium_price_unavailable),
        style = MaterialTheme.typography.bodyMedium,
        color = LocalBrandPalette.current.textSecondary,
    )
    TlButton(onClick = onRetry, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.settings_premium_retry))
    }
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
        Text(stringResource(R.string.premium_body), style = MaterialTheme.typography.bodySmall, color = tc.TextSecondary)
        if (status.subscribed) {
            ManageSubscriptionButton()
        } else {
            Text(
                stringResource(R.string.premium_terms),
                style = MaterialTheme.typography.bodySmall,
                color = tc.TextSecondary,
            )
            PremiumRestoreButton()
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
        if (buying) return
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
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        val buttonMod = Modifier.fillMaxWidth()
        if (filled) {
            TlButton(
                onClick = ::startPurchase,
                // GB-137 area 6 #5: no purchase until Play has answered with the offer.
                enabled = !buying && offer.loaded,
                modifier = buttonMod,
            ) { Text(text) }
        } else {
            TextButton(
                onClick = ::startPurchase,
                // GB-137 area 6 #5: no purchase until Play has answered with the offer.
                enabled = !buying && offer.loaded,
                modifier = buttonMod,
            ) { Text(text) }
        }
        PendingPurchaseNote()
    }
}

@Composable
private fun PendingPurchaseNote() {
    val notice by rememberPremiumAccess().purchaseNotice.collectAsStateWithLifecycle()
    if (notice != PremiumPurchaseNotice.PENDING) return
    Text(
        text = stringResource(R.string.p0_10_billing_pending),
        color = LocalBrandPalette.current.goldTagText,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
    )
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
    val period = offer.quote?.plan(plan)?.freeTrialPeriod
    val days = PaywallTimelinePlanner.fromPeriod(period)?.trialDays ?: 0
    return when (PaywallCopy.cta(offer.loaded, period)) {
        PaywallCta.LOADING -> stringResource(R.string.premium_price_loading)
        PaywallCta.TRIAL_DAYS -> stringResource(R.string.paywall_cta_trial, days)
        PaywallCta.TRIAL_OTHER -> stringResource(R.string.premium_subscribe)
        PaywallCta.CONTINUE -> stringResource(R.string.paywall_cta_continue)
    }
}

/** Renewal terms for the plan on the button. The price is Play's formatted price. */
@Composable
internal fun premiumTermsText(plan: PremiumPlan, offer: PremiumOfferUiState): String {
    val quote = offer.quote?.plan(plan)
    val price = quote?.let { PaywallPlanMath.charged(it, LocalLocale.current.platformLocale) }
    val hasTrial = TrialPeriod.parse(quote?.freeTrialPeriod) != null
    return when (PaywallCopy.legal(plan, price != null, hasTrial)) {
        PaywallLegal.NO_PRICE_TRIAL -> stringResource(R.string.paywall_legal_no_price_trial)
        PaywallLegal.NO_PRICE -> stringResource(R.string.paywall_legal_no_price)
        PaywallLegal.TRIAL_YEAR -> stringResource(R.string.paywall_legal_trial_year, price.orEmpty())
        PaywallLegal.TRIAL_MONTH -> stringResource(R.string.paywall_legal_trial_month, price.orEmpty())
        PaywallLegal.PAID_YEAR -> stringResource(R.string.paywall_legal_paid_year, price.orEmpty())
        PaywallLegal.PAID_MONTH -> stringResource(R.string.paywall_legal_paid_month, price.orEmpty())
    }
}

private fun PremiumFeature.lockedMessage(): Int = when (this) {
    PremiumFeature.TELEGRAM -> R.string.premium_locked_telegram
    PremiumFeature.ANALYTICS -> R.string.premium_locked_analytics
    PremiumFeature.WEEKLY_GOAL -> R.string.premium_locked_goal
    PremiumFeature.MAP -> R.string.premium_locked_map
    PremiumFeature.TAX -> R.string.premium_locked_tax
    PremiumFeature.SCANNER -> R.string.premium_locked_scanner
    PremiumFeature.CAMERA -> R.string.premium_locked_camera
    PremiumFeature.EXPORT, PremiumFeature.EXPENSE_EXPORT -> R.string.premium_locked_export
    PremiumFeature.SMART_FILE_IMPORT -> R.string.premium_locked_smart_import
}
