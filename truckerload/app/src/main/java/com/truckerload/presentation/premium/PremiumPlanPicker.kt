package com.truckerload.presentation.premium

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.premium.PaywallPlanMath
import com.truckerload.domain.premium.PremiumOfferQuote
import com.truckerload.domain.premium.PremiumPlan
import com.truckerload.domain.premium.PremiumPlanQuote
import com.truckerload.domain.premium.TrialPeriod
import com.truckerload.domain.premium.TrialPeriodUnit
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.LocalBrandPalette
import com.truckerload.presentation.theme.LocalReduceMotion
import com.truckerload.presentation.theme.pressScale

/** Selected plan survives rotation. Yearly until the driver picks monthly. */
@Composable
fun rememberPremiumPlan(initial: PremiumPlan = PremiumPlan.YEARLY) = rememberSaveable { mutableStateOf(initial) }

/**
 * Monthly / yearly choice. Drawn only when Play returned the yearly base plan; otherwise
 * the paywall looks exactly like the single monthly plan.
 */
@Composable
fun PremiumPlanPicker(quote: PremiumOfferQuote?, selected: PremiumPlan, onSelect: (PremiumPlan) -> Unit) {
    val yearly = quote?.yearly ?: return
    val monthly = quote.monthly ?: return
    val brand = LocalBrandPalette.current
    val locale = LocalLocale.current.platformLocale
    val percent = quote.yearlySavingsPercent
    val saved = PaywallPlanMath.savings(quote, locale)
    val perMonth = PaywallPlanMath.perMonth(quote, locale)
    val badge = when {
        percent != null && saved != null -> stringResource(R.string.paywall_plan_save_amount, percent, saved)
        percent != null -> stringResource(R.string.premium_plan_save, percent)
        else -> null
    }
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.premium_plan_picker_title),
            color = brand.textSecondary,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
        PlanChoices(
            yearly = PlanChoice(yearly, badge, perMonth, PaywallPlanMath.charged(yearly, locale)),
            monthly = PlanChoice(monthly, null, null, PaywallPlanMath.charged(monthly, locale)),
            selected = selected,
            pick = onSelect,
        )
    }
}

private data class PlanChoice(val plan: PremiumPlanQuote, val badge: String?, val perMonth: String?, val price: String?)

@Composable
private fun PlanChoices(yearly: PlanChoice, monthly: PlanChoice, selected: PremiumPlan, pick: (PremiumPlan) -> Unit) {
    // Large fonts stack the plans so prices never wrap mid-number (6#14).
    val stacked = LocalDensity.current.fontScale > STACKED_FONT_SCALE
    val cards: @Composable (Modifier) -> Unit = { cardModifier ->
        PlanCard(
            plan = yearly.plan,
            selected = selected == PremiumPlan.YEARLY,
            badge = yearly.badge,
            perMonth = yearly.perMonth,
            priceText = yearly.price,
            onClick = { pick(PremiumPlan.YEARLY) },
            modifier = cardModifier,
        )
        PlanCard(
            plan = monthly.plan,
            selected = selected == PremiumPlan.MONTHLY,
            badge = null,
            perMonth = null,
            priceText = monthly.price,
            onClick = { pick(PremiumPlan.MONTHLY) },
            modifier = cardModifier,
        )
    }
    if (stacked) {
        Column(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) { cards(Modifier.fillMaxWidth()) }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) { cards(Modifier.weight(1f)) }
    }
}

@Composable
private fun PlanCard(
    plan: PremiumPlanQuote,
    selected: Boolean,
    badge: String?,
    perMonth: String?,
    priceText: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val brand = LocalBrandPalette.current
    val yearly = plan.plan == PremiumPlan.YEARLY
    val priceRes = if (yearly) R.string.premium_plan_price_year else R.string.premium_plan_price_month
    val shape = RoundedCornerShape(16.dp)
    val border = when {
        yearly || selected -> BorderStroke(2.dp, Brush.horizontalGradient(listOf(brand.goldStart, brand.goldEnd)))
        else -> BorderStroke(1.dp, brand.cardBorder)
    }
    Column(
        modifier = modifier
            .heightIn(min = 88.dp)
            .pressScale()
            .then(
                if (yearly) {
                    Modifier.drawBehind {
                        drawRoundRect(
                            color = brand.goldStart.copy(alpha = if (selected) 0.28f else 0.16f),
                            cornerRadius = CornerRadius(18.dp.toPx()),
                        )
                    }
                } else {
                    Modifier
                },
            )
            .clip(shape)
            .background(brand.card)
            .border(border, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        if (selected) {
            Icon(
                AppIcons.CheckCircle,
                contentDescription = null,
                tint = brand.goldStart,
                modifier = Modifier.size(20.dp).align(Alignment.End),
            )
        }
        PlanCardCopy(
            PlanCopyBits(yearly, priceRes, priceText, perMonth, plan.freeTrialPeriod, badge),
        )
    }
}

@Composable
private fun PlanCardCopy(copy: PlanCopyBits) {
    val yearly = copy.yearly
    val priceRes = copy.priceRes
    val price = copy.price
    val perMonth = copy.perMonth
    val trial = copy.trial
    val badge = copy.badge
    val brand = LocalBrandPalette.current
    Text(
        text = stringResource(if (yearly) R.string.premium_plan_yearly else R.string.premium_plan_monthly),
        color = brand.textPrimary,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
    )
    price?.let {
        Text(
            stringResource(priceRes, it),
            color = brand.textPrimary,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    if (yearly) {
        perMonth?.let {
            Text(
                stringResource(R.string.paywall_plan_per_month, it),
                color = brand.textSecondary,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
    trialLabel(trial)?.let {
        Text(
            stringResource(R.string.premium_plan_trial, it),
            color = brand.textSecondary,
            style = MaterialTheme.typography.bodySmall,
        )
    }
    badge?.let { SavingsBadge(it) }
}

@Composable
private fun SavingsBadge(text: String) {
    val brand = LocalBrandPalette.current
    val reduceMotion = LocalReduceMotion.current
    val badgeScale = remember { Animatable(if (reduceMotion) 1f else BADGE_START) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            badgeScale.snapTo(1f)
        } else {
            badgeScale.animateTo(
                1f,
                spring(dampingRatio = BADGE_DAMPING, stiffness = BADGE_STIFFNESS),
            )
        }
    }
    Text(
        text = text,
        color = brand.goldOnGold,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .graphicsLayer {
                scaleX = badgeScale.value
                scaleY = badgeScale.value
            }
            .clip(CircleShape)
            .background(Brush.horizontalGradient(listOf(brand.goldStart, brand.goldEnd)))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

/** "14 days", "1 month"... from Play's ISO period; null when Play sent no trial. */
@Composable
internal fun trialLabel(isoPeriod: String?): String? {
    val period = TrialPeriod.parse(isoPeriod) ?: return null
    val res = when (period.unit) {
        TrialPeriodUnit.DAYS -> R.plurals.premium_trial_days
        TrialPeriodUnit.WEEKS -> R.plurals.premium_trial_weeks
        TrialPeriodUnit.MONTHS -> R.plurals.premium_trial_months
        TrialPeriodUnit.YEARS -> R.plurals.premium_trial_years
    }
    return pluralStringResource(res, period.count, period.count)
}

private data class PlanCopyBits(
    val yearly: Boolean,
    val priceRes: Int,
    val price: String?,
    val perMonth: String?,
    val trial: String?,
    val badge: String?,
)

private const val STACKED_FONT_SCALE = 1.25f
private const val BADGE_DAMPING = 0.55f
private const val BADGE_STIFFNESS = 380f
private const val BADGE_START = 0.82f
