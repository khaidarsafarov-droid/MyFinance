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

@Suppress("LongMethod") // One linear column of header rows.
@Composable
internal fun GoalProgressHero(
    progress: WeeklyGoalProgress,
    motionSettled: Boolean,
    onStartEdit: () -> Unit,
) {
    val brand = LocalBrandPalette.current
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
    val verdict = GoalHeadline.verdict(progress)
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

    Text(
        text = stringResource(R.string.goal_earned_label),
        color = onHeroSecondary,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp),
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
                textDecoration = TextDecoration.Underline,
            ),
            modifier = Modifier
                .padding(start = 4.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(role = Role.Button, onClickLabel = editLabel, onClick = onStartEdit)
                .padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 6.dp),
            maxLines = 1,
        )
    }
    GoalHeroBar(
        progressFraction = (progress.progressPercent / 100f).coerceIn(0f, 1f),
        expectedFraction = if (met) 0f else expectedFraction,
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
                modifier = Modifier.weight(1f),
            )
            HeroTile(
                label = stringResource(R.string.goal_tile_avg_pace),
                value = GoalHeadline.averagePerDay(progress).wholeDollars(),
                modifier = Modifier.weight(1f),
            )
        } else {
            HeroTile(
                label = stringResource(R.string.goal_tile_remaining),
                value = progress.remainingAmount.wholeDollars(),
                modifier = Modifier.weight(1f),
            )
            HeroTile(
                label = stringResource(R.string.goal_tile_per_day),
                value = progress.dailyTargetNeeded.wholeDollars(),
                modifier = Modifier.weight(1f),
            )
        }
    }
    GoalLoadsContextLine(progress = progress)
}
