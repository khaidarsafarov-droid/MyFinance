package com.truckerload.domain.goal

import com.truckerload.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoalNetMathTest {
    private val base = WeeklyGoalProgress(
        targetAmount = Money.fromDollars(10_000.0),
        currentGross = Money.fromDollars(10_500.0),
        progressPercent = 105f,
        remainingAmount = Money.ZERO,
        daysActiveCalendar = 5,
        daysRemainingInWeek = 2,
        totalActiveDays = 5.0,
        actualDailyYield = Money.ZERO,
        dailyTargetNeeded = Money.ZERO,
        expectedGrossByNow = Money.fromDollars(7_143.0),
        paceStatus = PaceStatus.GOAL_MET,
        weekLabel = "",
        weekNumber = 48,
        year = 2026,
    )

    @Test
    fun afterDieselSubtractsFuelAndReopensTheGoal() {
        val net = GoalNetMath.afterDiesel(base, Money.fromDollars(1_500.0))
        assertEquals(Money.fromDollars(9_000.0), net.currentGross)
        assertEquals(Money.fromDollars(1_000.0), net.remainingAmount)
        assertEquals(Money.fromDollars(500.0), net.dailyTargetNeeded)
        assertEquals(PaceStatus.BEHIND, net.paceStatus)
        assertEquals(90f, net.progressPercent, 0.01f)
    }

    @Test
    fun breakevenGrossModeIncludesDiesel() {
        val b = GoalNetMath.breakeven(
            earned = Money.fromDollars(3_000.0),
            fixedCosts = Money.fromDollars(2_500.0),
            weekDiesel = Money.fromDollars(1_450.0),
            mode = GoalViewMode.GROSS,
        )!!
        assertEquals(Money.fromDollars(3_950.0), b.threshold)
        assertFalse(b.reached)
        assertEquals(Money.fromDollars(950.0), b.left)
    }

    @Test
    fun breakevenAfterDieselUsesFixedOnly() {
        val b = GoalNetMath.breakeven(
            earned = Money.fromDollars(6_750.0),
            fixedCosts = Money.fromDollars(2_500.0),
            weekDiesel = Money.fromDollars(1_450.0),
            mode = GoalViewMode.AFTER_DIESEL,
        )!!
        assertTrue(b.reached)
        assertEquals(Money.ZERO, b.left)
    }

    @Test
    fun noFixedCostsNoBreakeven() {
        assertNull(GoalNetMath.breakeven(Money.fromDollars(1.0), Money.ZERO, Money.ZERO, GoalViewMode.GROSS))
    }
}
