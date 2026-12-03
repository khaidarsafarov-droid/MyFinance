package com.truckerload.domain.goal

import com.truckerload.domain.money.Money

/** Header basis: gross, or gross minus this week's diesel. */
enum class GoalViewMode { GROSS, AFTER_DIESEL }

/** Weekly breakeven mark on the header bar. */
data class GoalBreakeven(
    /** Amount on the current basis that covers fixed truck costs (and diesel in gross mode). */
    val threshold: Money,
    val reached: Boolean,
    /** Still needed to reach [threshold]; zero once reached. */
    val left: Money,
)

/**
 * "After diesel" view and weekly breakeven (Gemini Goal review, larger idea #1).
 * The goal amount stays as entered; only the earned side changes basis.
 */
object GoalNetMath {
    fun afterDiesel(progress: WeeklyGoalProgress, weekDiesel: Money): WeeklyGoalProgress {
        val net = progress.currentGross - weekDiesel.coerceAtLeast(Money.ZERO)
        val target = progress.targetAmount
        val met = target.isPositive() && net >= target
        val livePace = progress.dailyTargetNeeded.isPositive() || progress.paceStatus == PaceStatus.GOAL_MET
        return progress.copy(
            currentGross = net,
            progressPercent = WeeklyGoalCalculator.displayPercent(net.cents, target.cents),
            remainingAmount = (target - net).coerceAtLeast(Money.ZERO),
            // Zero gross-basis pace means a past week, unless the gross goal was already met.
            dailyTargetNeeded = if (livePace) {
                GoalMoneyMath.dailyTarget(target, net, progress.daysRemainingInWeek)
            } else {
                progress.dailyTargetNeeded
            },
            paceStatus = when {
                met -> PaceStatus.GOAL_MET
                progress.paceStatus == PaceStatus.GOAL_MET -> PaceStatus.BEHIND
                else -> progress.paceStatus
            },
        )
    }

    /**
     * Null without fixed costs. Gross mode: fixed + diesel must be covered by gross.
     * After-diesel mode: fixed costs must be covered by gross − diesel.
     */
    fun breakeven(earned: Money, fixedCosts: Money, weekDiesel: Money, mode: GoalViewMode): GoalBreakeven? {
        if (!fixedCosts.isPositive()) return null
        val threshold = when (mode) {
            GoalViewMode.GROSS -> fixedCosts + weekDiesel.coerceAtLeast(Money.ZERO)
            GoalViewMode.AFTER_DIESEL -> fixedCosts
        }
        val reached = earned >= threshold
        return GoalBreakeven(
            threshold = threshold,
            reached = reached,
            left = (threshold - earned).coerceAtLeast(Money.ZERO),
        )
    }
}
