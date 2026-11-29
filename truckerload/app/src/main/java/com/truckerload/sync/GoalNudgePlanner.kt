package com.truckerload.sync

import com.truckerload.domain.money.Money
import java.time.DayOfWeek
import java.time.LocalDateTime

/** The two goal pushes a week (GB-73): Thursday afternoon re-load, Saturday evening wrap-up. */
enum class GoalNudgeSlot { THURSDAY, SATURDAY }

/** What a slot says, or nothing. */
enum class GoalNudgeKind { PUSH, WEEK_MET, WEEK_SHORT }

/** Pure decisions for [GoalNudgeWorker]; no Android types so they stay unit-testable. */
object GoalNudgePlanner {
    private const val THURSDAY_FROM = 13
    private const val THURSDAY_TO = 18
    private const val SATURDAY_FROM = 17
    private const val SATURDAY_TO = 20
    private val THURSDAY_HOURS = THURSDAY_FROM..THURSDAY_TO
    private val SATURDAY_HOURS = SATURDAY_FROM..SATURDAY_TO

    fun slot(now: LocalDateTime): GoalNudgeSlot? = when {
        now.dayOfWeek == DayOfWeek.THURSDAY && now.hour in THURSDAY_HOURS -> GoalNudgeSlot.THURSDAY
        now.dayOfWeek == DayOfWeek.SATURDAY && now.hour in SATURDAY_HOURS -> GoalNudgeSlot.SATURDAY
        else -> null
    }

    /**
     * Thursday only nudges while there is still money to make and a work day to make it on.
     * Saturday sums the week up either way. Nothing without a goal or once a slot already rang.
     */
    fun kind(slot: GoalNudgeSlot, goal: Money, gross: Money, workDaysLeft: Int, alreadySent: Boolean): GoalNudgeKind? {
        if (alreadySent || !goal.isPositive()) return null
        val met = gross.cents >= goal.cents
        return when (slot) {
            GoalNudgeSlot.THURSDAY -> if (!met && workDaysLeft > 0) GoalNudgeKind.PUSH else null
            GoalNudgeSlot.SATURDAY -> if (met) GoalNudgeKind.WEEK_MET else GoalNudgeKind.WEEK_SHORT
        }
    }

    /** Once-per-week key for a slot, e.g. `2026-W48-THURSDAY`. */
    fun sentKey(year: Int, week: Int, slot: GoalNudgeSlot): String = "$year-W$week-${slot.name}"
}
