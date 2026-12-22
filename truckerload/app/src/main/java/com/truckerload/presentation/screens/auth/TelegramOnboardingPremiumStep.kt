package com.truckerload.presentation.screens.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.premium.PremiumOfferQuote
import com.truckerload.domain.premium.PremiumPlan
import com.truckerload.presentation.components.TlButton
import com.truckerload.presentation.components.TlOutlinedButton
import com.truckerload.presentation.premium.OnboardingPremiumFeatures
import com.truckerload.presentation.premium.PaywallLegalLinks
import com.truckerload.presentation.premium.PremiumOfferUiState
import com.truckerload.presentation.premium.PremiumPurchaseButton
import com.truckerload.presentation.premium.PremiumRestoreButton
import com.truckerload.presentation.premium.premiumTermsText
import com.truckerload.presentation.premium.rememberPremiumAccess
import com.truckerload.presentation.premium.rememberPremiumPlan
import com.truckerload.presentation.theme.LocalBrandPalette
import com.truckerload.presentation.theme.LocalTruckColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

@Composable
internal fun TelegramOnboardingPremiumStep(onLater: () -> Unit) {
    val access = rememberPremiumAccess()
    var attempt by remember { mutableIntStateOf(0) }
    var quote by remember { mutableStateOf<PremiumOfferQuote?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(access, attempt) {
        failed = false
        quote = null
        val loaded = withTimeoutOrNull(TelegramOnboardingFlow.PLAY_PRICE_TIMEOUT_MS) {
            // GB-137 area 6 #13: never swallow cancellation, so leaving the step does not mark the price as failed.
            val result = runCatching { access.loadOffer() }
            val error = result.exceptionOrNull()
            if (error is CancellationException) throw error
            result.getOrNull()
        }
        if (TelegramOnboardingFlow.hasPlayPrice(loaded)) {
            quote = loaded
        } else {
            failed = true
        }
    }
    PremiumStepBody(
        quote = quote,
        failed = failed,
        onRetry = { attempt += 1 },
        onLater = onLater,
    )
}

@Composable
private fun PremiumStepBody(quote: PremiumOfferQuote?, failed: Boolean, onRetry: () -> Unit, onLater: () -> Unit) {
    val tc = LocalTruckColors.current
    val brand = LocalBrandPalette.current
    val status = TelegramOnboardingFlow.premiumLoad(quote, failed)
    val offer = remember(quote) { playOffer(quote) }
    var plan by rememberPremiumPlan()
    Text(
        text = stringResource(R.string.telegram_onboarding_premium_title),
        style = MaterialTheme.typography.titleMedium,
        color = brand.goldTagText,
    )
    Text(
        text = stringResource(R.string.telegram_onboarding_premium_body),
        style = MaterialTheme.typography.bodyMedium,
        color = tc.TextPrimary,
    )
    // Every paid tool, not only the Telegram bot (t740u).
    OnboardingPremiumFeatures()
    val failed = status == TelegramPremiumLoad.FAILED
    // GB-137 area 6 #13: after a Play error hide the plan cards; the error text and Retry stay below.
    if (!failed) {
        PlanToggle(quote = quote, failed = failed, plan = plan, pick = { plan = it })
    }
    PremiumCta(status = status, offer = offer, plan = plan, retry = onRetry)
    // Real secondary button: outlined, tinted, 48 dp tall, so "Later" reads as tappable (t739u).
    TlOutlinedButton(onClick = onLater, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.telegram_onboarding_later))
    }
    Text(
        text = stringResource(R.string.telegram_onboarding_skip_hint),
        style = MaterialTheme.typography.bodySmall,
        color = tc.TextSecondary,
    )
}

@Composable
private fun PlanToggle(quote: PremiumOfferQuote?, failed: Boolean, plan: PremiumPlan, pick: (PremiumPlan) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(space = 8.dp)) {
        PremiumPlanCard(
            plan = PremiumPlan.MONTHLY,
            quote = quote,
            failed = failed,
            selected = plan == PremiumPlan.MONTHLY,
            onClick = { pick(PremiumPlan.MONTHLY) },
            modifier = Modifier.weight(1f),
        )
        PremiumPlanCard(
            plan = PremiumPlan.YEARLY,
            quote = quote,
            failed = failed,
            selected = plan == PremiumPlan.YEARLY,
            onClick = { pick(PremiumPlan.YEARLY) },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun PremiumPlanCard(
    plan: PremiumPlan,
    quote: PremiumOfferQuote?,
    failed: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val playPrice = TelegramOnboardingFlow.playFormattedPrice(quote, plan)
    val price = if (playPrice != null) {
        stringResource(TelegramOnboardingFlow.priceWithPeriodRes(plan), playPrice)
    } else {
        // GB-137 area 3 #10: after a Play error the cards stop saying "Loading" next to Retry.
        stringResource(if (failed) R.string.premium_price_unavailable else R.string.premium_price_loading)
    }
    val trial = TelegramOnboardingFlow.trialDays(quote?.plan(plan))
    val savings = savingsLabel(plan, quote, catalog = false)
    val card = modifier.heightIn(min = 52.dp)
    if (selected) {
        TlButton(onClick = onClick, modifier = card) {
            PremiumPlanCardCopy(plan = plan, price = price, trialDays = trial, savings = savings)
        }
    } else {
        TlOutlinedButton(onClick = onClick, modifier = card) {
            PremiumPlanCardCopy(plan = plan, price = price, trialDays = trial, savings = savings)
        }
    }
}

@Composable
private fun PremiumPlanCardCopy(plan: PremiumPlan, price: String, trialDays: Int?, savings: String?) {
    Column(verticalArrangement = Arrangement.spacedBy(space = 2.dp)) {
        Text(
            text = stringResource(planTitle(plan)),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(text = price, style = MaterialTheme.typography.bodyMedium)
        if (trialDays != null) {
            Text(
                text = pluralStringResource(R.plurals.p0_01_premium_trial_badge, trialDays, trialDays),
                style = MaterialTheme.typography.labelMedium,
            )
        }
        if (savings != null) {
            Text(text = savings, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun savingsLabel(plan: PremiumPlan, quote: PremiumOfferQuote?, catalog: Boolean): String? {
    val percent = if (plan == PremiumPlan.YEARLY) {
        TelegramOnboardingFlow.yearlySavingsPercent(quote, catalog)
    } else {
        null
    }
    val label = stringResource(R.string.p0_01_premium_save_badge, percent ?: 0)
    return label.takeIf { percent != null }
}

@Composable
private fun PremiumCta(status: TelegramPremiumLoad, offer: PremiumOfferUiState, plan: PremiumPlan, retry: () -> Unit) {
    when (status) {
        TelegramPremiumLoad.LOADING -> {
            // GB-137 area 3 #16: centred under the plan cards instead of hugging the left edge.
            Box(modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = LocalBrandPalette.current.primary)
            }
        }

        TelegramPremiumLoad.FAILED -> {
            Column(verticalArrangement = Arrangement.spacedBy(space = 8.dp)) {
                Text(
                    text = stringResource(R.string.p0_01_premium_price_failed),
                    color = LocalTruckColors.current.TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
                TlOutlinedButton(onClick = retry, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.p0_01_premium_price_retry))
                }
            }
        }

        TelegramPremiumLoad.READY -> {
            // GB-137 area 6 #2: Play subscription rules. The CTA shows the real trial/price, with the
            // auto-renew terms, Terms and Privacy, and Restore on the same screen as the buy button.
            PremiumPurchaseButton(
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                offer = offer,
                plan = plan,
            )
            Text(
                text = premiumTermsText(plan, offer),
                style = MaterialTheme.typography.labelSmall,
                color = LocalTruckColors.current.TextSecondary,
            )
        }
    }
    PaywallLegalLinks()
    PremiumRestoreButton()
}

private fun playOffer(quote: PremiumOfferQuote?): PremiumOfferUiState = PremiumOfferUiState().also {
    it.quote = quote
    it.loaded = TelegramOnboardingFlow.hasPlayPrice(quote)
}

private fun planTitle(plan: PremiumPlan): Int = when (plan) {
    PremiumPlan.MONTHLY -> R.string.p0_01_premium_monthly
    PremiumPlan.YEARLY -> R.string.p0_01_premium_yearly
}
