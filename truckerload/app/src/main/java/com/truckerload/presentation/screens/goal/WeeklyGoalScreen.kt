package com.truckerload.presentation.screens.goal

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.domain.goal.DayPlanRow
import com.truckerload.domain.goal.GoalHeadline
import com.truckerload.domain.goal.GoalNetMath
import com.truckerload.domain.goal.GoalPlanTools
import com.truckerload.domain.goal.GoalViewMode
import com.truckerload.domain.goal.PaceStatus
import com.truckerload.domain.goal.WeeklyGoalProgress
import com.truckerload.domain.premium.PremiumFeature
import com.truckerload.presentation.components.WeeklyGoalSkeleton
import com.truckerload.presentation.components.verticalContentScroll
import com.truckerload.presentation.premium.PremiumPaywallOverlay
import com.truckerload.presentation.premium.PremiumTeaserCard
import com.truckerload.presentation.premium.rememberPremiumAccess
import com.truckerload.presentation.theme.LocalBrandPalette
import com.truckerload.presentation.theme.focusAfterNavigate
import com.truckerload.presentation.utils.useNavigationRail
import com.truckerload.presentation.utils.useTwoPaneLayout
import com.truckerload.utils.FeedbackManager
import com.truckerload.utils.GoalCelebrationStore
import java.time.LocalDate

@Composable
fun WeeklyGoalScreen(motionSettled: Boolean = true) {
    val context = LocalContext.current
    val viewModel: GoalViewModel = hiltViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val progress = uiState.progress
    LaunchedEffect(motionSettled) {
        if (motionSettled) viewModel.onMotionSettled()
    }
    LaunchedEffect(
        motionSettled,
        progress?.paceStatus,
        progress?.weekNumber,
        progress?.year,
        progress?.targetAmount,
    ) {
        if (!motionSettled) return@LaunchedEffect
        val current = progress ?: return@LaunchedEffect
        if (current.paceStatus == PaceStatus.GOAL_MET &&
            !GoalCelebrationStore.wasCelebrated(
                context,
                current.weekNumber,
                current.year,
                current.targetAmount.cents / 100.0,
            )
        ) {
            GoalCelebrationStore.markCelebrated(
                context,
                current.weekNumber,
                current.year,
                current.targetAmount.cents / 100.0,
            )
            FeedbackManager.onGoalReached()
        }
    }

    val premium by rememberPremiumAccess().status.collectAsStateWithLifecycle()
    var paywallOpen by remember { mutableStateOf(false) }
    if (paywallOpen) {
        PremiumPaywallOverlay(PremiumFeature.WEEKLY_GOAL, onDismiss = { paywallOpen = false })
    }
    val brand = LocalBrandPalette.current
    // Phone chrome already applies the status-bar inset. A second scaffold inset
    // would leave a page-colored band above the hero.
    val windowInsets = if (useNavigationRail()) {
        WindowInsets.safeDrawing
    } else {
        WindowInsets(0, 0, 0, 0)
    }
    Scaffold(containerColor = brand.page, contentWindowInsets = windowInsets) { padding ->
        if (uiState.isLoading || progress == null) {
            WeeklyGoalSkeleton(
                modifier = Modifier
                    .fillMaxSize()
                    .background(brand.page)
                    .padding(padding),
            )
            return@Scaffold
        }
        WeeklyGoalContent(
            progress = progress,
            dayPlan = uiState.dayPlan,
            motionSettled = motionSettled,
            isEditingGoal = uiState.isEditingGoal,
            goalInput = uiState.goalInput,
            goalError = uiState.goalError,
            isSavingGoal = uiState.isSavingGoal,
            suggestedGoals = uiState.suggestedGoals,
            onStartEdit = viewModel::startEditingGoal,
            onGoalInputChange = viewModel::onGoalInputChange,
            onSaveGoal = viewModel::saveGoal,
            onCancelEdit = viewModel::cancelEditingGoal,
            onSuggestedGoal = viewModel::applySuggestedGoal,
            lastWeekGross = uiState.lastWeekGross,
            onQuickGoal = viewModel::saveGoalAmount,
            paceUnlocked = premium.allows(PremiumFeature.WEEKLY_GOAL),
            onOpenPremium = { paywallOpen = true },
            basis = uiState.basis,
            onModeChange = viewModel::setViewMode,
            fixedCostsInput = uiState.fixedCostsInput,
            onFixedCostsChange = viewModel::onFixedCostsInputChange,
            onNudgesChange = viewModel::setNudgesEnabled,
            tools = uiState.tools,
            onToggleOffDay = viewModel::toggleOffDay,
            modifier = Modifier
                .fillMaxSize()
                .focusAfterNavigate(key = "weekly-goal", enabled = motionSettled)
                .padding(padding),
        )
    }
}

@Suppress("LongMethod")
@Composable
internal fun WeeklyGoalContent(
    progress: WeeklyGoalProgress,
    dayPlan: List<DayPlanRow>?,
    motionSettled: Boolean,
    isEditingGoal: Boolean,
    goalInput: String,
    goalError: String?,
    isSavingGoal: Boolean,
    suggestedGoals: List<Double>,
    onStartEdit: () -> Unit,
    onGoalInputChange: (String) -> Unit,
    onSaveGoal: () -> Unit,
    onCancelEdit: () -> Unit,
    onSuggestedGoal: (Double) -> Unit,
    modifier: Modifier = Modifier,
    lastWeekGross: Double = 0.0,
    onQuickGoal: (Double) -> Unit = onSuggestedGoal,
    paceUnlocked: Boolean = true,
    onOpenPremium: () -> Unit = {},
    basis: GoalBasisUi = GoalBasisUi(),
    onModeChange: (GoalViewMode) -> Unit = {},
    fixedCostsInput: String = "",
    onFixedCostsChange: (String) -> Unit = {},
    onNudgesChange: (Boolean) -> Unit = {},
    tools: GoalPlanToolsUi = GoalPlanToolsUi(),
    onToggleOffDay: (LocalDate) -> Unit = {},
) {
    // The day plan stays on gross (it is built from load shares); only the header switches basis.
    val headerProgress = if (basis.mode == GoalViewMode.AFTER_DIESEL) {
        GoalNetMath.afterDiesel(progress, basis.weekDiesel)
    } else {
        progress
    }
    val hero: @Composable () -> Unit = {
        GoalHeroCard(
            progress = headerProgress,
            isEditingGoal = isEditingGoal,
            goalInput = goalInput,
            goalError = goalError,
            isSavingGoal = isSavingGoal,
            suggestedGoals = suggestedGoals,
            onStartEdit = onStartEdit,
            onGoalInputChange = onGoalInputChange,
            onSaveGoal = onSaveGoal,
            onCancelEdit = onCancelEdit,
            onSuggestedGoal = onSuggestedGoal,
            motionSettled = motionSettled,
            lastWeekGross = lastWeekGross,
            onQuickGoal = onQuickGoal,
            basis = GoalHeroBasis(
                basis = basis,
                grossProgress = progress,
                onModeChange = onModeChange,
                fixedCostsInput = fixedCostsInput,
                onFixedCostsChange = onFixedCostsChange,
                onNudgesChange = onNudgesChange,
            ),
            streakWeeks = GoalPlanTools.streak(tools.history),
        )
    }
    val plan: @Composable () -> Unit = {
        if (paceUnlocked) {
            WeeklyGoalDayPlanCard(
                progress = progress,
                dayPlan = dayPlan,
                motionSettled = motionSettled,
                tools = tools,
                onToggleOffDay = onToggleOffDay,
            )
        } else {
            // Free goal: target and progress above. Pace / day plan is a soft Premium teaser.
            PremiumTeaserCard(
                title = stringResource(R.string.goal_premium_teaser_title),
                body = stringResource(R.string.goal_premium_teaser_body),
                action = stringResource(R.string.premium_teaser_open),
                onOpen = onOpenPremium,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }
    GoalColumns(
        sections = GoalSections(
            hero = hero,
            loadNeed = { GoalLoadNeedSection(progress) },
            plan = plan,
            history = { GoalHistoryCard(history = tools.history, currentGross = progress.currentGross) },
        ),
        modifier = modifier,
    )
}

/** Screen blocks, arranged in one column on phones and two on wide tablets. */
internal class GoalSections(
    val hero: @Composable () -> Unit,
    val loadNeed: @Composable () -> Unit,
    val plan: @Composable () -> Unit,
    val history: @Composable () -> Unit,
)

@Composable
private fun GoalColumns(sections: GoalSections, modifier: Modifier = Modifier) {
    val brand = LocalBrandPalette.current
    val bottomGap = if (useNavigationRail()) 24.dp else 96.dp
    if (useTwoPaneLayout()) {
        // Tablet: hero, helper and history on the left; the day plan stays visible on the right.
        Row(modifier = modifier.background(brand.page)) {
            Column(modifier = Modifier.weight(1f).verticalContentScroll()) {
                sections.hero()
                Spacer(Modifier.height(16.dp))
                sections.loadNeed()
                sections.history()
                Spacer(Modifier.height(bottomGap))
            }
            Column(modifier = Modifier.weight(1f).verticalContentScroll()) {
                Spacer(Modifier.height(16.dp))
                sections.plan()
                Spacer(Modifier.height(bottomGap))
            }
        }
        return
    }
    Column(modifier = modifier.background(brand.page).verticalContentScroll()) {
        sections.hero()
        Spacer(Modifier.height(16.dp))
        sections.loadNeed()
        sections.plan()
        Spacer(Modifier.height(16.dp))
        sections.history()
        Spacer(Modifier.height(bottomGap))
    }
}

/** Loads are gross, so the helper works on the gross remainder. */
@Composable
private fun GoalLoadNeedSection(progress: WeeklyGoalProgress) {
    if (!showsLoadNeed(progress)) return
    GoalLoadNeedCard(
        remaining = progress.remainingAmount,
        workDaysLeft = progress.daysRemainingInWeek,
        weekRate = GoalHeadline.ratePerMile(progress.currentGross, progress.totalMiles),
    )
    Spacer(Modifier.height(16.dp))
}

private fun showsLoadNeed(p: WeeklyGoalProgress): Boolean =
    p.targetAmount.isPositive() && p.remainingAmount.isPositive() && p.daysRemainingInWeek > 0
