package com.truckerload.presentation.premium

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.domain.money.Money
import com.truckerload.domain.premium.PremiumPlan
import com.truckerload.domain.premium.ShownTouch
import com.truckerload.domain.premium.TrialNumbers
import com.truckerload.domain.premium.TrialTouch
import com.truckerload.presentation.theme.LocalBrandPalette
import com.truckerload.presentation.theme.SoftUiShapes
import com.truckerload.presentation.utils.MoneyFormat

/** Midnight & Gold bottom sheet for one trial touch. Every button just closes it or buys. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TrialTouchSheet(shown: ShownTouch, onDismiss: () -> Unit) {
    val brand = LocalBrandPalette.current
    val subscribed by rememberPremiumAccess().isSubscribed.collectAsStateWithLifecycle()
    // The Play sheet opening is not a purchase. Dismiss only after Play reports subscribed.
    LaunchedEffect(subscribed) {
        if (subscribed) onDismiss()
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = brand.card,
    ) {
        TrialTouchContent(shown, onDismiss)
    }
}

/** The sheet body, separate so a Robolectric render can draw it without the popup window. */
@Composable
internal fun TrialTouchContent(shown: ShownTouch, onDismiss: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when (shown.touch) {
            TrialTouch.WEEK_RECAP -> WeekRecap(shown, onDismiss)
            TrialTouch.VALUE_REPORT -> ValueReport(shown, onDismiss)
            TrialTouch.TRIAL_ENDED -> TrialEnded(shown.numbers, onDismiss)
        }
    }
}

@Composable
private fun WeekRecap(shown: ShownTouch, onDismiss: () -> Unit) {
    val n = shown.numbers
    SheetTitle(stringResource(R.string.trial_touch1_title))
    SheetText(stringResource(R.string.trial_touch1_body, loadsText(n.loads), money(n.grossCents), money(n.dieselCents)))
    val rpm = n.avgRpm
    SheetText(
        if (rpm != null) {
            stringResource(R.string.trial_touch1_rpm, MoneyFormat.formatCurrency(rpm, 2), money(n.netAfterDieselCents))
        } else {
            stringResource(R.string.trial_touch1_net, money(n.netAfterDieselCents))
        },
    )
    val days = shown.daysLeft.coerceAtLeast(1)
    val left = pluralStringResource(R.plurals.premium_trial_days, days, days)
    SheetText(stringResource(R.string.trial_touch1_access, left))
    GoldButton(stringResource(R.string.trial_touch1_ok), onDismiss)
}

@Composable
private fun ValueReport(shown: ShownTouch, onDismiss: () -> Unit) {
    val n = shown.numbers
    val offer = rememberPremiumOffer()
    // Like iOS: the yearly plan is preselected; the buy button falls back to monthly without it.
    var plan by rememberPremiumPlan(PremiumPlan.YEARLY)
    val days = shown.daysLeft.coerceAtLeast(1)
    val inDays = pluralStringResource(R.plurals.premium_trial_days, days, days)
    SheetTitle(stringResource(R.string.trial_touch2_title, inDays))
    SheetText(stringResource(R.string.trial_touch2_body, loadsText(n.loads), money(n.grossCents)))
    SheetText(stringResource(R.string.trial_touch2_warning, inDays))
    val monthly = offer.price
    val yearly = offer.quote?.yearly?.formattedPrice?.takeIf { it.isNotBlank() }
    val priceLine = when {
        monthly != null && yearly != null -> stringResource(R.string.trial_touch2_price_both, monthly, yearly)
        monthly != null -> stringResource(R.string.trial_touch2_price_month, monthly)
        else -> null
    }
    priceLine?.let { SheetText(it, bold = true) }
    SheetText(stringResource(R.string.trial_touch2_honest))
    PremiumPlanPicker(quote = offer.quote, selected = plan, onSelect = { plan = it })
    PremiumPurchaseButton(
        modifier = Modifier.fillMaxWidth(),
        offer = offer,
        plan = plan,
        label = stringResource(R.string.trial_touch2_keep),
    )
    TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.trial_touch2_later))
    }
}

@Composable
private fun TrialEnded(n: TrialNumbers, onDismiss: () -> Unit) {
    val offer = rememberPremiumOffer()
    SheetTitle(stringResource(R.string.trial_touch3_title))
    SheetText(stringResource(R.string.trial_touch3_body, loadsText(n.loads)))
    SheetText(stringResource(R.string.trial_touch3_more))
    val price = offer.price
    PremiumPurchaseButton(
        modifier = Modifier.fillMaxWidth(),
        offer = offer,
        plan = PremiumPlan.MONTHLY,
        label = if (price != null) {
            stringResource(R.string.trial_touch3_back_price, price)
        } else {
            stringResource(R.string.trial_touch3_back)
        },
    )
    TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.trial_touch3_stay))
    }
}

@Composable
private fun SheetTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = LocalBrandPalette.current.goldTagText,
    )
}

@Composable
private fun SheetText(text: String, bold: Boolean = false) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        color = LocalBrandPalette.current.textPrimary,
    )
}

@Composable
private fun GoldButton(text: String, onClick: () -> Unit) {
    val brand = LocalBrandPalette.current
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = SoftUiShapes.Button,
        colors = ButtonDefaults.buttonColors(containerColor = brand.goldEnd, contentColor = brand.goldOnGold),
    ) {
        Text(text, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun loadsText(loads: Int): String = pluralStringResource(R.plurals.trial_loads_count, loads, loads)

private fun money(cents: Long): String = MoneyFormat.formatCurrency(Money.fromCents(cents), 0)
