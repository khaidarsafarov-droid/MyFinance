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
import com.truckerload.domain.goal.GoalHeadline
import com.truckerload.domain.goal.GoalVerdictKind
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

@Suppress("LongMethod") // One linear column: amount, chips, custom button.
@Composable
internal fun GoalEmptyHero(
    progress: WeeklyGoalProgress,
    suggestedGoals: List<Double>,
    lastWeekGross: Double,
    onQuickGoal: (Double) -> Unit,
    onCustom: () -> Unit,
    viewingCurrentWeek: Boolean = true,
) {
    val brand = LocalBrandPalette.current
    val onHero = brand.heroText
    val onHeroSecondary = onHero.copy(alpha = HERO_SECONDARY_ALPHA)
    Text(
        text = stringResource(R.string.goal_empty_earned),
        color = onHeroSecondary,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp),
    )
    Text(
        text = progress.currentGross.wholeDollars(),
        color = onHero,
        fontWeight = FontWeight.Bold,
        fontSize = 40.sp,
        lineHeight = 44.sp,
        style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
        maxLines = 1,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp),
    )
    if (viewingCurrentWeek) {
        GoalEmptySetters(
            suggestedGoals = suggestedGoals,
            lastWeekGross = lastWeekGross,
            onQuickGoal = onQuickGoal,
            onCustom = onCustom,
            onHero = onHero,
            onHeroSecondary = onHeroSecondary,
        )
    }
    GoalLoadsContextLine(progress = progress)
}

/** Goal chips and the custom-amount button. Hidden on a closed week. */
@Composable
private fun GoalEmptySetters(
    suggestedGoals: List<Double>,
    lastWeekGross: Double,
    onQuickGoal: (Double) -> Unit,
    onCustom: () -> Unit,
    onHero: Color,
    onHeroSecondary: Color,
) {
    Text(
        text = stringResource(R.string.goal_empty_cta),
        color = onHero,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp),
    )
    Text(
        text = if (lastWeekGross > 0.0) {
            stringResource(R.string.goal_empty_source_last_week, MoneyFormat.formatCurrency(lastWeekGross))
        } else {
            stringResource(R.string.goal_empty_source_default)
        },
        color = onHeroSecondary,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 2.dp),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        suggestedGoals.take(MAX_QUICK_GOALS).forEach { goal ->
            GoldGoalChip(
                label = GoalHeadline.compactGoal(goal),
                description = stringResource(
                    R.string.goal_quick_set_cd,
                    MoneyFormat.formatCurrency(goal),
                ),
                onClick = { onQuickGoal(goal) },
                modifier = Modifier.weight(1f),
            )
        }
    }
    CustomAmountButton(onHero = onHero, onCustom = onCustom)
    Text(
        text = stringResource(R.string.ux_goal_ownership_hint),
        color = onHeroSecondary,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp),
    )
}

@Composable
private fun GoldGoalChip(label: String, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val brand = LocalBrandPalette.current
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Brush.horizontalGradient(listOf(brand.goldStart, brand.goldEnd)))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = brand.goldOnGold,
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
internal fun GoalMetBadge(modifier: Modifier = Modifier) {
    val brand = LocalBrandPalette.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(Brush.horizontalGradient(listOf(brand.goldStart, brand.goldEnd)))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            AppIcons.Check,
            contentDescription = null,
            tint = brand.goldOnGold,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = stringResource(R.string.goal_met_badge),
            color = brand.goldOnGold,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 4.dp),
            maxLines = 1,
        )
    }
}

@Composable
private fun CustomAmountButton(onHero: Color, onCustom: () -> Unit) {
    Box(
        modifier = Modifier
            .padding(start = 16.dp, end = 16.dp, top = 8.dp)
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, onHero.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onCustom),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.goal_custom_amount),
            color = onHero,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** "3 loads · 3,150 mi · $2.60/mi" — hidden until the week has a load. */
@Composable
internal fun GoalLoadsContextLine(progress: WeeklyGoalProgress) {
    if (progress.loadsCount <= 0) return
    val brand = LocalBrandPalette.current
    val parts = buildList {
        add(pluralStringResource(R.plurals.goal_loads_count, progress.loadsCount, progress.loadsCount))
        if (progress.totalMiles > 0.0) add(MoneyFormat.formatMiles(progress.totalMiles))
        GoalHeadline.ratePerMile(progress.currentGross, progress.totalMiles)?.let { add(MoneyFormat.formatRpm(it)) }
    }
    Text(
        text = parts.joinToString(" · "),
        color = brand.heroText,
        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        modifier = Modifier
            .padding(start = 16.dp, end = 16.dp, top = 12.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(Color.White.copy(alpha = 0.12f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

private const val MAX_QUICK_GOALS = 3
