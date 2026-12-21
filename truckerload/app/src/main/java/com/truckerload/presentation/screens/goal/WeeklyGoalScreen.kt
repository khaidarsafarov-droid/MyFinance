package com.truckerload.presentation.screens.goal

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.domain.goal.DayPlanRow
import com.truckerload.domain.goal.GoalHeadline
import com.truckerload.domain.goal.GoalNetMath
import com.truckerload.domain.goal.GoalPlanTools
import com.truckerload.domain.goal.GoalViewMode
import com.truckerload.domain.goal.PaceStatus
import com.truckerload.domain.goal.WeeklyGoalProgress
import com.truckerload.domain.premium.PremiumFeature
import com.truckerload.presentation.components.LocalWinCelebration
import com.truckerload.presentation.components.WeeklyGoalSkeleton
import com.truckerload.presentation.components.verticalContentScroll
import com.truckerload.presentation.motion.rememberEntranceWindow
import com.truckerload.presentation.motion.staggeredEntrance
import com.truckerload.presentation.premium.PremiumPaywallOverlay
import com.truckerload.presentation.theme.LocalBrandPalette
import com.truckerload.presentation.theme.focusAfterNavigate
import com.truckerload.presentation.utils.useNavigationRail
import com.truckerload.presentation.utils.useTwoPaneLayout
import com.truckerload.utils.FeedbackManager
import com.truckerload.utils.GoalCelebrationStore
import java.time.LocalDate

@Composable
fun WeeklyGoalScreen(motionSettled: Boolean = true) {
    val viewModel: GoalViewModel = hiltViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val progress = uiState.progress
    LaunchedEffect(motionSettled) {
        if (motionSettled) viewModel.onMotionSettled()
    }
    GoalCelebrationEffect(motionSettled, progress, uiState.viewingCurrentWeek)

    // Same contextual paywall the rest of the app opens from a teaser. The goal
    // numbers stay free; pace, day plan, and after-diesel open this overlay.
    var paywallOpen by remember { mutableStateOf(false) }
    if (paywallOpen) {
        PremiumPaywallOverlay(PremiumFeature.WEEKLY_GOAL, onDismiss = { paywallOpen = false })
    }
    val goalPremium = rememberGoalPremium { paywallOpen = true }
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
            basis = uiState.basis,
            onModeChange = viewModel::setViewMode,
            fixedCostsInput = uiState.fixedCostsInput,
            onFixedCostsChange = viewModel::onFixedCostsInputChange,
            onNudgesChange = viewModel::setNudgesEnabled,
            premium = goalPremium,
            tools = uiState.tools,
            onToggleOffDay = viewModel::toggleOffDay,
            paging = GoalWeekPaging(
                viewingCurrentWeek = uiState.viewingCurrentWeek,
                onPreviousWeek = { viewModel.stepWeek(-1) },
                onNextWeek = { viewModel.stepWeek(1) },
                onBackToCurrentWeek = viewModel::backToCurrentWeek,
            ),
            modifier = Modifier
                .fillMaxSize()
                .focusAfterNavigate(key = "weekly-goal", enabled = motionSettled)
                .padding(padding),
        )
    }
}

/** One haptic "goal reached" per week and target, after the tab transition settles. */
@Composable
private fun GoalCelebrationEffect(motionSettled: Boolean, progress: WeeklyGoalProgress?, viewingCurrentWeek: Boolean) {
    val context = LocalContext.current
    val celebration = LocalWinCelebration.current
    LaunchedEffect(
        motionSettled,
        viewingCurrentWeek,
        progress?.paceStatus,
        progress?.weekNumber,
        progress?.year,
        progress?.targetAmount,
    ) {
        // A closed week that already met the goal must not celebrate while browsing history.
        if (!motionSettled || !viewingCurrentWeek) return@LaunchedEffect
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
            celebration.play()
        }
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
    goalError: GoalInputError?,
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
    basis: GoalBasisUi = GoalBasisUi(),
    onModeChange: (GoalViewMode) -> Unit = {},
    fixedCostsInput: String = "",
    onFixedCostsChange: (String) -> Unit = {},
    onNudgesChange: (Boolean) -> Unit = {},
    premium: GoalPremiumUi = GoalPremiumUi(),
    tools: GoalPlanToolsUi = GoalPlanToolsUi(),
    onToggleOffDay: (LocalDate) -> Unit = {},
    paging: GoalWeekPaging = GoalWeekPaging(),
) {
    // The day plan stays on gross (it is built from load shares); only the header switches basis.
    // Free users stay on gross: after-diesel is Premium.
    val headerProgress = when {
        !premium.unlocked -> progress
        basis.mode == GoalViewMode.AFTER_DIESEL -> GoalNetMath.afterDiesel(progress, basis.weekDiesel)
        basis.mode == GoalViewMode.AFTER_ALL_COSTS -> GoalNetMath.onBasis(progress, basis.weekNet)
        else -> progress
    }
    val playEntrance = rememberEntranceWindow(progress.weekNumber)
    val hero: @Composable () -> Unit = {
        Box(Modifier.staggeredEntrance(0, playEntrance)) {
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
                    premium = premium.unlocked,
                    onOpenPaywall = premium.onOpen,
                ),
                streakWeeks = if (premium.unlocked) GoalPlanTools.streak(tools.history) else 0,
                paging = paging,
            )
        }
    }
    val plan: @Composable () -> Unit = {
        Box(Modifier.staggeredEntrance(1, playEntrance)) {
            WeeklyGoalDayPlanCard(
                progress = progress,
                dayPlan = dayPlan,
                motionSettled = motionSettled,
                tools = tools,
                onToggleOffDay = onToggleOffDay,
                viewingCurrentWeek = paging.viewingCurrentWeek,
            )
        }
    }
    val gross = progress.currentGross
    val historyCard: @Composable () -> Unit = {
        Box(Modifier.staggeredEntrance(2, playEntrance)) {
            GoalHistoryCard(history = tools.history, currentGross = gross)
        }
    }
    GoalColumns(
        sections = GoalSections(
            hero = hero,
            // Free users get one teaser (on the day plan); the helper is named in it, not shown twice.
            loadNeed = { if (premium.unlocked) GoalLoadNeedSection(progress, paging.viewingCurrentWeek) },
            plan = { GoalPremiumTeaser(premium, content = plan) },
            history = { if (premium.unlocked) historyCard() },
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
        // A gutter between the columns and the same top edge for both (8#14).
        Row(
            modifier = modifier.background(brand.page).padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(modifier = Modifier.weight(1f).verticalContentScroll()) {
                sections.hero()
                Spacer(Modifier.height(16.dp))
                sections.loadNeed()
                sections.history()
                Spacer(Modifier.height(bottomGap))
            }
            Column(modifier = Modifier.weight(1f).verticalContentScroll()) {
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

/** Loads are gross, so the helper works on the gross remainder. Closed weeks have nothing left to plan. */
@Composable
private fun GoalLoadNeedSection(progress: WeeklyGoalProgress, viewingCurrentWeek: Boolean) {
    if (!showsLoadNeed(progress, viewingCurrentWeek)) return
    GoalLoadNeedCard(
        remaining = progress.remainingAmount,
        workDaysLeft = progress.daysRemainingInWeek,
        weekRate = GoalHeadline.ratePerMile(progress.currentGross, progress.totalMiles),
    )
    Spacer(Modifier.height(16.dp))
}

private fun showsLoadNeed(p: WeeklyGoalProgress, viewingCurrentWeek: Boolean): Boolean = viewingCurrentWeek &&
    p.targetAmount.isPositive() &&
    p.remainingAmount.isPositive() &&
    p.daysRemainingInWeek > 0
