package com.truckerload.presentation.screens.goal

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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

@Suppress("LongMethod") // Linear hero layout; sections live in GoalProgressHero / GoalEmptyHero.
@Composable
internal fun GoalHeroCard(
    progress: WeeklyGoalProgress,
    isEditingGoal: Boolean,
    goalInput: String,
    goalError: GoalInputError?,
    isSavingGoal: Boolean,
    suggestedGoals: List<Double>,
    onStartEdit: () -> Unit,
    onGoalInputChange: (String) -> Unit,
    onSaveGoal: () -> Unit,
    onCancelEdit: () -> Unit,
    onSuggestedGoal: (Double) -> Unit,
    motionSettled: Boolean,
    modifier: Modifier = Modifier,
    lastWeekGross: Double = 0.0,
    onQuickGoal: (Double) -> Unit = onSuggestedGoal,
    basis: GoalHeroBasis = GoalHeroBasis(),
    streakWeeks: Int = 0,
    paging: GoalWeekPaging = GoalWeekPaging(),
) {
    val brand = LocalBrandPalette.current
    val openDrawer = LocalOpenDrawer.current
    val showMenu = !useNavigationRail()
    val onHero = brand.heroText

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
            .background(Brush.horizontalGradient(listOf(brand.heroStart, brand.heroEnd)))
            .padding(bottom = 20.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 12.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showMenu) {
                IconButton(
                    onClick = openDrawer,
                    modifier = Modifier.size(UiDimens.ToolbarTouchTarget),
                ) {
                    Icon(
                        AppIcons.Menu,
                        contentDescription = stringResource(R.string.common_menu),
                        tint = onHero,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            if (!isEditingGoal && paging.viewingCurrentWeek) {
                Box(
                    modifier = Modifier
                        .size(UiDimens.ToolbarTouchTarget)
                        .clickable(role = Role.Button, onClick = onStartEdit),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            AppIcons.Edit,
                            contentDescription = stringResource(R.string.goal_edit_target),
                            tint = onHero,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
        Text(
            text = stringResource(R.string.goal_screen_title),
            color = onHero,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 2.dp),
        )
        GoalWeekSwitcher(
            weekLabel = progress.weekLabel,
            paging = paging,
            onHero = onHero,
            accent = brand.goldOnHero,
            modifier = Modifier.padding(top = 2.dp),
        )
        val met = !isEditingGoal && GoalHeadline.isGoalMet(progress)
        if (met || (!isEditingGoal && streakWeeks >= 2)) {
            Row(
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (met) GoalMetBadge()
                GoalStreakChip(weeks = streakWeeks)
            }
        }
        when {
            isEditingGoal -> Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(brand.card)
                    .padding(16.dp),
            ) {
                WeeklyGoalEditForm(
                    goalInput = goalInput,
                    goalError = goalError,
                    isSavingGoal = isSavingGoal,
                    suggestedGoals = suggestedGoals,
                    onGoalInputChange = onGoalInputChange,
                    onSaveGoal = onSaveGoal,
                    onCancelEdit = onCancelEdit,
                    onSuggestedGoal = onSuggestedGoal,
                    fixedCostsInput = basis.fixedCostsInput,
                    onFixedCostsChange = basis.onFixedCostsChange,
                    fixedCostsLocked = !basis.premium,
                    onFixedCostsLocked = basis.onOpenPaywall,
                    nudges = GoalNudgeToggle(on = basis.basis.nudgesOn, onChange = basis.onNudgesChange),
                )
            }

            !progress.targetAmount.isPositive() -> GoalEmptyHero(
                progress = progress,
                suggestedGoals = suggestedGoals,
                lastWeekGross = lastWeekGross,
                onQuickGoal = onQuickGoal,
                onCustom = onStartEdit,
                viewingCurrentWeek = paging.viewingCurrentWeek,
            )

            else -> GoalProgressHero(
                progress = progress,
                motionSettled = motionSettled,
                onStartEdit = onStartEdit,
                basis = basis,
                viewingCurrentWeek = paging.viewingCurrentWeek,
            )
        }
    }
}

/** Header basis bundle so the hero signature stays short. */
internal data class GoalHeroBasis(
    val basis: GoalBasisUi = GoalBasisUi(),
    /** Gross-basis progress, for the "gross − diesel" sub-line. */
    val grossProgress: WeeklyGoalProgress? = null,
    val onModeChange: (GoalViewMode) -> Unit = {},
    val fixedCostsInput: String = "",
    val onFixedCostsChange: (String) -> Unit = {},
    val onNudgesChange: (Boolean) -> Unit = {},
    /** False for free users: pace, per-day need, after-diesel and breakeven are Premium. */
    val premium: Boolean = true,
    /** Opens the paywall from a locked tile or the fixed-costs row. */
    val onOpenPaywall: () -> Unit = {},
)

internal fun Money.wholeDollars(): String = MoneyFormat.formatCurrency(this, decimals = 0)

/** Secondary hero labels: brighter than heroTextMuted so they hold up in cab glare. */
internal const val HERO_SECONDARY_ALPHA = 0.88f

@Composable
internal fun GoalHeroBar(
    progressFraction: Float,
    expectedFraction: Float,
    motionSettled: Boolean,
    contentDescription: String,
    modifier: Modifier = Modifier,
    breakevenFraction: Float = 0f,
) {
    val reduce = LocalReduceMotion.current
    val brand = LocalBrandPalette.current
    var play by remember { mutableStateOf(motionSettled || reduce) }
    LaunchedEffect(motionSettled, reduce) {
        if (motionSettled || reduce) play = true
    }
    val fill by animateFloatAsState(
        targetValue = if (play) progressFraction else 0f,
        animationSpec = if (reduce || !play) snap() else tween(motionDurationMs(reduce, 700)),
        label = "goalHeroFill",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(16.dp)
            .semantics { this.contentDescription = contentDescription },
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.28f)),
        )
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth(fill.coerceIn(0f, 1f))
                .height(6.dp)
                .clip(RoundedCornerShape(50))
                .background(Brush.horizontalGradient(listOf(brand.goldStart, brand.goldEnd))),
        )
        if (play && breakevenFraction > 0f) {
            BreakevenDot(fraction = breakevenFraction)
        }
        if (play && expectedFraction > 0f) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxWidth(expectedFraction.coerceIn(0.04f, 0.96f)),
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(3.dp)
                        .height(16.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White),
                )
            }
        }
    }
}

/** Breakeven: hollow gold dot, so it reads differently from the schedule tick. */
@Composable
private fun BoxScope.BreakevenDot(fraction: Float) {
    val brand = LocalBrandPalette.current
    Box(
        modifier = Modifier
            .align(Alignment.CenterStart)
            .fillMaxWidth(fraction.coerceIn(MARKER_MIN_FRACTION, MARKER_MAX_FRACTION)),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .size(12.dp)
                .clip(CircleShape)
                .background(brand.heroStart)
                .border(2.dp, brand.goldOnHero, CircleShape),
        )
    }
}

private const val MARKER_MIN_FRACTION = 0.03f
private const val MARKER_MAX_FRACTION = 0.97f

@Composable
internal fun HeroTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = LocalBrandPalette.current.heroText,
    onClick: (() -> Unit)? = null,
) {
    val openLabel = stringResource(R.string.goal_premium_teaser_action)
    val tap = if (onClick == null) {
        Modifier
    } else {
        Modifier.clickable(role = Role.Button, onClickLabel = openLabel, onClick = onClick)
    }
    Column(
        modifier = modifier
            .heightIn(min = 72.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.14f))
            .then(tap)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(
            text = label,
            color = LocalBrandPalette.current.heroText.copy(alpha = HERO_SECONDARY_ALPHA),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = value,
            color = valueColor,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
            modifier = Modifier.padding(top = 4.dp),
            maxLines = 1,
        )
    }
}
