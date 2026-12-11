package com.truckerload.domain.goal

import com.truckerload.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoalHeadlineTest {

    private fun progress(target: Long, current: Long, expected: Long, daysActive: Int = 4) = WeeklyGoalProgress(
        targetAmount = Money.fromDollars(target.toDouble()),
        currentGross = Money.fromDollars(current.toDouble()),
        progressPercent = 0f,
        remainingAmount = Money.ZERO,
        daysActiveCalendar = daysActive,
        daysRemainingInWeek = 7 - daysActive,
        totalActiveDays = 0.0,
        actualDailyYield = Money.ZERO,
        dailyTargetNeeded = Money.ZERO,
        expectedGrossByNow = Money.fromDollars(expected.toDouble()),
        paceStatus = PaceStatus.BEHIND,
        weekLabel = "",
        weekNumber = 1,
        year = 2026,
    )

    @Test
    fun behindScheduleReportsShortfall() {
        val v = GoalHeadline.verdict(progress(15_000, 8_200, 8_571))
        assertEquals(GoalVerdictKind.BEHIND, v.kind)
        assertEquals(Money.fromDollars(371.0), v.amount)
    }

    @Test
    fun aheadOfScheduleReportsLead() {
        val v = GoalHeadline.verdict(progress(15_000, 9_000, 8_580))
        assertEquals(GoalVerdictKind.AHEAD, v.kind)
        assertEquals(Money.fromDollars(420.0), v.amount)
    }

    @Test
    fun smallGapReadsAsOnPace() {
        assertEquals(GoalVerdictKind.ON_PACE, GoalHeadline.verdict(progress(15_000, 8_560, 8_571)).kind)
    }

    @Test
    fun metGoalShowsSurplusAndAverageNeverNegative() {
        val p = progress(12_000, 13_250, 12_000, daysActive = 7)
        assertTrue(GoalHeadline.isGoalMet(p))
        assertEquals(GoalVerdictKind.MET, GoalHeadline.verdict(p).kind)
        assertEquals(Money.fromDollars(1_250.0), GoalHeadline.overGoal(p))
        assertEquals(Money.fromCents(189_286L), GoalHeadline.averagePerDay(p))
        assertEquals(Money.ZERO, GoalHeadline.overGoal(progress(12_000, 5_000, 6_000)))
    }

    @Test
    fun noGoalHasNoVerdict() {
        val p = progress(0, 8_200, 0)
        assertFalse(GoalHeadline.isGoalMet(p))
        assertEquals(GoalVerdictKind.NONE, GoalHeadline.verdict(p).kind)
    }

    @Test
    fun ratePerMileNeedsMiles() {
        assertEquals(2.6, GoalHeadline.ratePerMile(Money.fromDollars(8_190.0), 3_150.0)!!, 0.001)
        assertNull(GoalHeadline.ratePerMile(Money.fromDollars(100.0), 0.0))
    }

    @Test
    fun compactGoalUsesOneStyle() {
        assertEquals("\$12K", GoalHeadline.compactGoal(12_000.0))
        assertEquals("\$13.5K", GoalHeadline.compactGoal(13_500.0))
        assertEquals("\$13,250", GoalHeadline.compactGoal(13_250.0))
    }
}
