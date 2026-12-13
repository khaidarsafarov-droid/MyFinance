package com.truckerload.presentation.screens.goal

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.goal.GoalPlanTools
import com.truckerload.domain.goal.GoalWeekRecord
import com.truckerload.domain.money.Money
import com.truckerload.presentation.components.formKeyboard
import com.truckerload.presentation.components.formKeyboardActions
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.AppTextFieldDefaults
import com.truckerload.presentation.theme.LocalBrandPalette
import com.truckerload.presentation.utils.MoneyFormat

private const val RATE_MIN = 1.5f
private const val RATE_MAX = 4.5f
private const val RATE_STEP = 0.05f

@Composable
private fun GoalToolCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val brand = LocalBrandPalette.current
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(shape)
            .background(brand.card)
            .border(1.dp, brand.cardBorder, shape)
            .padding(16.dp),
    ) { content() }
}

/**
 * "What load do I need?" (Gemini Goal review, P2): turns the remainder into
 * miles at a rate the driver can slide, and checks a broker offer.
 */
@Composable
internal fun GoalLoadNeedCard(remaining: Money, workDaysLeft: Int, weekRate: Double?, modifier: Modifier = Modifier) {
    val brand = LocalBrandPalette.current
    val startRate = (weekRate ?: GoalPlanTools.DEFAULT_RATE_PER_MILE).toFloat().coerceIn(RATE_MIN, RATE_MAX)
    var rate by rememberSaveable { mutableFloatStateOf(startRate) }
    var offer by rememberSaveable { mutableStateOf("") }
    val need = GoalPlanTools.loadNeed(remaining, workDaysLeft, rate.toDouble()) ?: return
    GoalToolCard(modifier) {
        Text(
            text = stringResource(R.string.goal_need_title),
            color = brand.textPrimary,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = stringResource(R.string.goal_need_summary, remaining.wholeDollars(), workDaysLeft),
            color = brand.textSecondary,
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = stringResource(
                R.string.goal_need_one_load,
                MoneyFormat.formatMiles(need.milesOneLoad.toDouble()),
                MoneyFormat.formatRpm(rate.toDouble()),
            ),
            color = brand.textPrimary,
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 10.dp),
        )
        Text(
            text = stringResource(R.string.goal_need_two_loads, need.perLoadIfTwo.wholeDollars()),
            color = brand.textSecondary,
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
        )
        Text(
            text = stringResource(R.string.goal_need_rate_label, MoneyFormat.formatRpm(rate.toDouble())),
            color = brand.textSecondary,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(top = 8.dp),
        )
        Slider(
            value = rate,
            onValueChange = { rate = (kotlin.math.round(it / RATE_STEP) * RATE_STEP) },
            valueRange = RATE_MIN..RATE_MAX,
            colors = SliderDefaults.colors(thumbColor = brand.goldEnd, activeTrackColor = brand.goldEnd),
        )
        val onOffer: (String) -> Unit = { offer = WeeklyGoalInputValidator.sanitize(it) }
        OfferCheck(remaining = remaining, offer = offer, onOfferChange = onOffer)
    }
}

@Composable
private fun OfferCheck(remaining: Money, offer: String, onOfferChange: (String) -> Unit) {
    val brand = LocalBrandPalette.current
    OutlinedTextField(
        value = offer,
        onValueChange = onOfferChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.goal_need_offer_label)) },
        prefix = { Text(MoneyFormat.currencySymbol) },
        keyboardOptions = formKeyboard(KeyboardType.Decimal, done = true),
        keyboardActions = formKeyboardActions(),
        colors = AppTextFieldDefaults.outlined(),
        singleLine = true,
    )
    val offerMoney = WeeklyGoalInputValidator.parseGoalAmount(offer)?.let(Money::fromDollars) ?: return
    val left = GoalPlanTools.leftAfterOffer(remaining, offerMoney)
    Text(
        text = if (left.isPositive()) {
            stringResource(R.string.goal_need_offer_left, left.wholeDollars())
        } else {
            stringResource(R.string.goal_need_offer_closes)
        },
        color = if (left.isPositive()) brand.textPrimary else brand.primary,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 6.dp),
    )
}

/** Last closed weeks against the current goal, with change vs last week. */
@Composable
internal fun GoalHistoryCard(history: List<GoalWeekRecord>, currentGross: Money, modifier: Modifier = Modifier) {
    if (history.none { it.gross.isPositive() }) return
    val brand = LocalBrandPalette.current
    GoalToolCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.History, contentDescription = null, tint = brand.primary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.goal_history_title),
                color = brand.textPrimary,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }
        GoalPlanTools.changePercent(currentGross, history.first().gross)?.let { pct ->
            Text(
                text = stringResource(R.string.goal_history_vs_last, (if (pct > 0) "+" else "") + "$pct%"),
                color = brand.textSecondary,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        history.forEach { week -> GoalHistoryRow(week) }
    }
}

@Composable
private fun GoalHistoryRow(week: GoalWeekRecord) {
    val brand = LocalBrandPalette.current
    val metLabel = stringResource(R.string.goal_met_badge)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = week.label,
            color = brand.textSecondary,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
            maxLines = 1,
        )
        if (week.met) {
            Icon(AppIcons.Check, contentDescription = metLabel, tint = brand.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = week.gross.wholeDollars(),
            color = brand.textPrimary,
            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** Gold streak chip on the hero once two or more closed weeks in a row met the goal. */
@Composable
internal fun GoalStreakChip(weeks: Int, modifier: Modifier = Modifier) {
    if (weeks < 2) return
    val brand = LocalBrandPalette.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(percent = 50))
            .border(1.dp, brand.goldOnHero, RoundedCornerShape(percent = 50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(AppIcons.Star, contentDescription = null, tint = brand.goldOnHero, modifier = Modifier.size(16.dp))
        Text(
            text = pluralStringResource(R.plurals.goal_streak_weeks, weeks, weeks),
            color = brand.goldOnHero,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
}
