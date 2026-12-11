package com.truckerload.sync

import com.truckerload.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

class GoalNudgePlannerTest {
    private val goal = Money.fromDollars(12_000.0)

    @Test
    fun `slots are Thursday afternoon and Saturday evening only`() {
        // 2026-11-26 is a Thursday, 2026-11-28 a Saturday.
        assertEquals(GoalNudgeSlot.THURSDAY, GoalNudgePlanner.slot(LocalDateTime.of(2026, 11, 26, 15, 0)))
        assertNull(GoalNudgePlanner.slot(LocalDateTime.of(2026, 11, 26, 9, 0)))
        assertEquals(GoalNudgeSlot.SATURDAY, GoalNudgePlanner.slot(LocalDateTime.of(2026, 11, 28, 18, 30)))
        assertNull(GoalNudgePlanner.slot(LocalDateTime.of(2026, 11, 28, 22, 0)))
        assertNull(GoalNudgePlanner.slot(LocalDateTime.of(2026, 11, 27, 15, 0)))
    }

    @Test
    fun `thursday pushes only while short with work days left`() {
        val short = Money.fromDollars(8_000.0)
        assertEquals(GoalNudgeKind.PUSH, GoalNudgePlanner.kind(GoalNudgeSlot.THURSDAY, goal, short, 2, false))
        assertNull(GoalNudgePlanner.kind(GoalNudgeSlot.THURSDAY, goal, short, 0, false))
        assertNull(GoalNudgePlanner.kind(GoalNudgeSlot.THURSDAY, goal, Money.fromDollars(12_500.0), 2, false))
    }

    @Test
    fun `saturday sums the week up, once, and never without a goal`() {
        val sat = GoalNudgeSlot.SATURDAY
        assertEquals(GoalNudgeKind.WEEK_MET, GoalNudgePlanner.kind(sat, goal, Money.fromDollars(13_250.0), 0, false))
        assertEquals(GoalNudgeKind.WEEK_SHORT, GoalNudgePlanner.kind(sat, goal, Money.fromDollars(11_000.0), 0, false))
        assertNull(GoalNudgePlanner.kind(GoalNudgeSlot.SATURDAY, goal, Money.fromDollars(11_000.0), 0, true))
        assertNull(GoalNudgePlanner.kind(GoalNudgeSlot.SATURDAY, Money.ZERO, Money.fromDollars(11_000.0), 0, false))
    }

    @Test
    fun `sent key is per week and slot`() {
        assertEquals("2026-W48-THURSDAY", GoalNudgePlanner.sentKey(2026, 48, GoalNudgeSlot.THURSDAY))
    }
}
