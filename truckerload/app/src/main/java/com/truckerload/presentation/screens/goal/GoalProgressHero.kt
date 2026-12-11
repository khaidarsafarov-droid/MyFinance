package com.truckerload.presentation.screens.goal

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.truckerload.R
import com.truckerload.domain.goal.GoalBreakeven
import com.truckerload.domain.goal.GoalHeadline
import com.truckerload.domain.goal.GoalNetMath
import com.truckerload.domain.goal.GoalVerdict
import com.truckerload.domain.goal.GoalVerdictKind
import com.truckerload.domain.goal.GoalViewMode
import com.truckerload.domain.goal.WeeklyGoalCalculator
import com.truckerload.domain.goal.WeeklyGoalProgress
import com.truckerload.domain.money.Money
import com.truckerload.presentation.components.LocalOpenDrawer
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.LocalBrandPalette
import com.truckerload.presentation.theme.LocalReduceMotion
import com.truckerload.presentation.theme.UiDimens
import com.truckerload.presentation.theme.motionDurationMs
import com.truckerload.presentation.utils.MoneyFormat
import com.truckerload.presentation.utils.useNavigationRail

@Suppress("LongMethod") // One linear column of header rows.
@Composable
internal fun GoalProgressHero(
    progress: WeeklyGoalProgress,
    motionSettled: Boolean,
    onStartEdit: () -> Unit,
    basis: GoalHeroBasis = GoalHeroBasis(),
    viewingCurrentWeek: Boolean = true,
) {
    val brand = LocalBrandPalette.current
    val premium = basis.premium
    val mode = if (premium) basis.basis.mode else GoalViewMode.GROSS
    val breakeven = if (!premium) {
        null
    } else {
        GoalNetMath.breakeven(
            earned = progress.currentGross,
            fixedCosts = basis.basis.fixedCosts,
            weekDiesel = basis.basis.weekDiesel,
            mode = mode,
        )
    }
    val onHero = brand.heroText
    val onHeroSecondary = onHero.copy(alpha = HERO_SECONDARY_ALPHA)
    val met = GoalHeadline.isGoalMet(progress)
    val amount = progress.currentGross.wholeDollars()
    val target = progress.targetAmount.wholeDollars()
    val expected = progress.expectedGrossByNow.wholeDollars()
    val percent = WeeklyGoalCalculator.displayPercentLabel(
        progress.currentGross.cents,
        progress.targetAmount.cents,
    )
    val expectedFraction = (progress.expectedGrossByNow.cents.toFloat() / progress.targetAmount.cents)
        .coerceIn(0f, 1f)
    val verdict = if (premium) GoalHeadline.verdict(progress) else GoalVerdict(GoalVerdictKind.NONE)
    val verdictText = when (verdict.kind) {
        // The gold badge above already says "Goal met"; the caption stays quiet.
        GoalVerdictKind.MET -> ""

        GoalVerdictKind.AHEAD -> stringResource(R.string.goal_verdict_ahead, verdict.amount.wholeDollars())

        GoalVerdictKind.BEHIND -> stringResource(R.string.goal_verdict_behind, verdict.amount.wholeDollars())

        GoalVerdictKind.ON_PACE -> stringResource(R.string.goal_verdict_on_pace)

        GoalVerdictKind.NONE -> ""
    }
    val verdictColor = when (verdict.kind) {
        GoalVerdictKind.MET, GoalVerdictKind.AHEAD -> brand.goldOnHero
        else -> onHero
    }
    val barDescription = listOf(
        stringResource(R.string.goal_percent_caption, percent),
        stringResource(R.string.goal_expected_caption, expected),
        if (met) stringResource(R.string.goal_met_badge) else verdictText,
    ).filter { it.isNotEmpty() }.joinToString(", ")
    val editLabel = stringResource(R.string.goal_edit_target)
    val premiumValue = stringResource(R.string.goal_premium_value)
    val openPaywall = if (premium) null else basis.onOpenPaywall

    if (premium) {
        GoalBasisToggle(
            mode = mode,
            onModeChange = basis.onModeChange,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp),
        )
    }
    if (mode == GoalViewMode.AFTER_ALL_COSTS) {
        Text(
            text = stringResource(R.string.goal_after_all_costs_helper),
            color = onHeroSecondary,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp),
        )
    }
    Text(
        text = when (mode) {
            GoalViewMode.AFTER_DIESEL -> stringResource(R.string.goal_earned_after_diesel_label)
            GoalViewMode.AFTER_ALL_COSTS -> stringResource(R.string.goal_earned_after_all_costs_label)
            GoalViewMode.GROSS -> stringResource(R.string.goal_earned_label)
        },
        color = onHeroSecondary,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 4.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(
            text = amount,
            color = onHero,
            fontWeight = FontWeight.Bold,
            fontSize = 40.sp,
            lineHeight = 44.sp,
            style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
            maxLines = 1,
            modifier = Modifier.weight(1f, fill = false),
        )
        // One-thumb edit: the goal amount itself opens the editor.
        Text(
            text = stringResource(R.string.goal_of_amount, target),
            color = onHeroSecondary,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFeatureSettings = "tnum",
                textDecoration = if (viewingCurrentWeek) TextDecoration.Underline else null,
            ),
            modifier = Modifier.goalOfAmount(viewingCurrentWeek, editLabel, onStartEdit),
            maxLines = 1,
        )
    }
    val gross = basis.grossProgress
    if (mode == GoalViewMode.AFTER_DIESEL && gross != null) {
        Text(
            text = stringResource(
                R.string.goal_gross_minus_diesel,
                gross.currentGross.wholeDollars(),
                basis.basis.weekDiesel.wholeDollars(),
            ),
            color = onHeroSecondary,
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 2.dp),
        )
    }
    GoalHeroBar(
        breakevenFraction = breakeven?.let {
            (it.threshold.cents.toFloat() / progress.targetAmount.cents).coerceIn(0f, 1f)
        } ?: 0f,
        progressFraction = (progress.progressPercent / 100f).coerceIn(0f, 1f),
        expectedFraction = if (met || !premium) 0f else expectedFraction,
        motionSettled = motionSettled,
        contentDescription = barDescription,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp),
    )
    GoalCaptionRow(
        percentText = stringResource(R.string.goal_percent_caption, percent),
        expectedText = verdictText,
        color = onHero,
        expectedColor = verdictColor,
    )
    if (premium && (breakeven != null || viewingCurrentWeek)) {
        GoalBreakevenLine(breakeven = breakeven, onSetup = onStartEdit, allowSetup = viewingCurrentWeek)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (met) {
            HeroTile(
                label = stringResource(R.string.goal_tile_over_goal),
                value = "+" + GoalHeadline.overGoal(progress).wholeDollars(),
                valueColor = brand.goldOnHero,
                onClick = openPaywall,
                modifier = Modifier.weight(1f),
            )
            HeroTile(
                label = stringResource(R.string.goal_tile_avg_pace),
                value = if (premium) GoalHeadline.averagePerDay(progress).wholeDollars() else premiumValue,
                valueColor = if (premium) brand.heroText else brand.goldOnHero,
                onClick = openPaywall,
                modifier = Modifier.weight(1f),
            )
        } else {
            HeroTile(
                label = stringResource(R.string.goal_tile_remaining),
                value = progress.remainingAmount.wholeDollars(),
                onClick = openPaywall,
                modifier = Modifier.weight(1f),
            )
            HeroTile(
                label = stringResource(R.string.goal_tile_per_day),
                value = perDayLabel(progress, viewingCurrentWeek, premium, premiumValue),
                valueColor = if (premium) brand.heroText else brand.goldOnHero,
                onClick = openPaywall,
                modifier = Modifier.weight(1f),
            )
        }
    }
    // RPM is always on gross, whatever the header basis.
    GoalLoadsContextLine(progress = basis.grossProgress ?: progress)
}

/** "Gross | After diesel" pills on the hero. */
@Composable
private fun GoalBasisToggle(mode: GoalViewMode, onModeChange: (GoalViewMode) -> Unit, modifier: Modifier = Modifier) {
    val brand = LocalBrandPalette.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(Color.White.copy(alpha = 0.12f))
            .padding(3.dp),
    ) {
        listOf(
            GoalViewMode.GROSS to R.string.goal_basis_gross,
            GoalViewMode.AFTER_DIESEL to R.string.goal_basis_after_diesel,
            GoalViewMode.AFTER_ALL_COSTS to R.string.goal_basis_after_all_costs,
        ).forEach { (option, label) ->
            val selected = option == mode
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(if (selected) brand.goldStart else Color.Transparent)
                    .selectable(selected = selected, role = Role.Tab, onClick = { onModeChange(option) })
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(label),
                    color = if (selected) brand.goldOnGold else brand.heroText,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun Modifier.goalOfAmount(viewingCurrentWeek: Boolean, editLabel: String, onEdit: () -> Unit): Modifier {
    val target = Modifier.heightIn(min = 48.dp)
    val inset = Modifier.padding(start = 4.dp, end = 4.dp, top = 18.dp, bottom = 6.dp)
    if (!viewingCurrentWeek) return this.then(target).padding(start = 8.dp).then(inset)
    return this
        .then(target)
        .padding(start = 4.dp)
        .clip(RoundedCornerShape(8.dp))
        .clickable(role = Role.Button, onClickLabel = editLabel, onClick = onEdit)
        .then(inset)
}

/** Closed weeks have no remainder to spread, so the per-day tile stays blank instead of $0. */
@Composable
@Suppress("MaxLineLength")
private fun perDayLabel(progress: WeeklyGoalProgress, viewingCurrentWeek: Boolean, premium: Boolean, premiumValue: String): String = when {
    !premium -> premiumValue
    viewingCurrentWeek || progress.dailyTargetNeeded.isPositive() -> progress.dailyTargetNeeded.wholeDollars()
    else -> stringResource(R.string.goal_value_none)
}

/** Breakeven status, or a one-tap prompt to enter weekly fixed costs. */
@Composable
private fun GoalBreakevenLine(breakeven: GoalBreakeven?, onSetup: () -> Unit, allowSetup: Boolean) {
    val brand = LocalBrandPalette.current
    val text = when {
        breakeven == null -> stringResource(R.string.goal_breakeven_setup)

        breakeven.reached -> stringResource(R.string.goal_breakeven_reached, breakeven.threshold.wholeDollars())

        else -> stringResource(
            R.string.goal_breakeven_left,
            breakeven.left.wholeDollars(),
            breakeven.threshold.wholeDollars(),
        )
    }
    val canEdit = breakeven == null && allowSetup
    val tap = if (canEdit) Modifier.clickable(role = Role.Button, onClick = onSetup) else Modifier
    Box(
        modifier = Modifier
            .padding(top = 6.dp)
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .then(tap)
            .padding(start = 20.dp, end = 20.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = text,
            color = if (breakeven?.reached == true) {
                brand.goldOnHero
            } else {
                brand.heroText.copy(alpha = HERO_SECONDARY_ALPHA)
            },
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFeatureSettings = "tnum",
                textDecoration = if (canEdit) TextDecoration.Underline else null,
            ),
        )
    }
}
