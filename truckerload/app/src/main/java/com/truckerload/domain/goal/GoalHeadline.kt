package com.truckerload.domain.goal

import com.truckerload.domain.money.Money

/** Header verdict next to the "% of goal" caption. */
enum class GoalVerdictKind { NONE, MET, AHEAD, BEHIND, ON_PACE }

data class GoalVerdict(val kind: GoalVerdictKind, val amount: Money = Money.ZERO)

/**
 * Pure numbers for the Goal header (Gemini Goal review, P1): verdict against
 * the schedule marker, over-goal surplus, and average pace once the goal is met.
 */
object GoalHeadline {
    /** Within this band the header says "right on pace" instead of ±$12. */
    private const val ON_PACE_BAND_CENTS = 5_000L
    private const val CENTS_PER_DOLLAR = 100.0
    private const val THOUSAND = 1_000L
    private const val HUNDRED = 100L

    fun verdict(progress: WeeklyGoalProgress): GoalVerdict {
        val diff = progress.currentGross.cents - progress.expectedGrossByNow.cents
        return when {
            !progress.targetAmount.isPositive() -> GoalVerdict(GoalVerdictKind.NONE)
            progress.currentGross >= progress.targetAmount -> GoalVerdict(GoalVerdictKind.MET, overGoal(progress))
            kotlin.math.abs(diff) < ON_PACE_BAND_CENTS -> GoalVerdict(GoalVerdictKind.ON_PACE)
            diff > 0 -> GoalVerdict(GoalVerdictKind.AHEAD, Money.fromCents(diff))
            else -> GoalVerdict(GoalVerdictKind.BEHIND, Money.fromCents(-diff))
        }
    }

    fun isGoalMet(progress: WeeklyGoalProgress): Boolean =
        progress.targetAmount.isPositive() && progress.currentGross >= progress.targetAmount

    /** Never negative. */
    fun overGoal(p: WeeklyGoalProgress): Money = (p.currentGross - p.targetAmount).coerceAtLeast(Money.ZERO)

    /** Week gross ÷ calendar days so far (at least one). */
    fun averagePerDay(p: WeeklyGoalProgress): Money = p.currentGross.dividedBy(p.daysActiveCalendar.coerceAtLeast(1))

    /** Gross per loaded mile, or null without miles. */
    fun ratePerMile(gross: Money, m: Double): Double? = if (m > 0.0) gross.cents / CENTS_PER_DOLLAR / m else null

    /** $12K, $12.5K, $13,250 for odd amounts. */
    fun compactGoal(amount: Double): String {
        val whole = kotlin.math.round(amount).toLong()
        return when {
            whole % THOUSAND == 0L -> "$${whole / THOUSAND}K"
            whole % HUNDRED == 0L -> "$${whole / THOUSAND}.${(whole % THOUSAND) / HUNDRED}K"
            else -> "$" + java.lang.String.format(java.util.Locale.US, "%,d", whole)
        }
    }
}
