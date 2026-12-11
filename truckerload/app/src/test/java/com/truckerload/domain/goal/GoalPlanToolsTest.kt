package com.truckerload.domain.goal

import com.truckerload.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import java.time.LocalDate

class GoalPlanToolsTest {
    private val weekStart = LocalDate.of(2026, 11, 22)
    private val today = LocalDate.of(2026, 11, 25)

    private fun progress(target: Double, current: Double) = WeeklyGoalProgress(
        targetAmount = Money.fromDollars(target),
        currentGross = Money.fromDollars(current),
        progressPercent = 0f,
        remainingAmount = Money.fromDollars((target - current).coerceAtLeast(0.0)),
        daysActiveCalendar = 4,
        daysRemainingInWeek = 4,
        totalActiveDays = 4.0,
        actualDailyYield = Money.ZERO,
        dailyTargetNeeded = Money.fromDollars(1_700.0),
        expectedGrossByNow = Money.fromCents(857_143L),
        paceStatus = PaceStatus.BEHIND,
        weekLabel = "",
        weekNumber = 48,
        year = 2026,
    )

    @Test
    fun loadNeedTurnsRemainderIntoMiles() {
        val need = GoalPlanTools.loadNeed(Money.fromDollars(6_800.0), 3, 2.60)!!
        assertEquals(2_620, need.milesOneLoad)
        assertEquals(Money.fromDollars(3_400.0), need.perLoadIfTwo)
        assertNull(GoalPlanTools.loadNeed(Money.ZERO, 3, 2.6))
    }

    @Test
    fun offerCheck() {
        assertEquals(Money.fromDollars(800.0), GoalPlanTools.leftAfterOffer(Money.fromDollars(3_200.0), Money.fromDollars(2_400.0)))
        assertEquals(Money.ZERO, GoalPlanTools.leftAfterOffer(Money.fromDollars(3_200.0), Money.fromDollars(3_500.0)))
    }

    @Test
    fun streakStopsAtFirstMiss() {
        fun w(met: Boolean) = GoalWeekRecord(1, 2026, "", Money.ZERO, met)
        assertEquals(2, GoalPlanTools.streak(listOf(w(true), w(true), w(false), w(true))))
        assertEquals(0, GoalPlanTools.streak(listOf(w(false), w(true))))
    }

    @Test
    fun changePercentVsLastWeek() {
        assertEquals(8, GoalPlanTools.changePercent(Money.fromDollars(10_800.0), Money.fromDollars(10_000.0)))
        assertNull(GoalPlanTools.changePercent(Money.fromDollars(1.0), Money.ZERO))
    }

    @Test
    fun workDaysChangeScheduleAndNeededPerDay() {
        val off = setOf(LocalDate.of(2026, 11, 22), LocalDate.of(2026, 11, 28)) // Sunday + Saturday off
        val p = GoalWorkDays.adjust(progress(15_000.0, 8_200.0), weekStart, today, off)
        assertEquals(3, p.daysRemainingInWeek) // Wed, Thu, Fri
        assertEquals(Money.fromDollars(9_000.0), p.expectedGrossByNow) // 3 of 5 work days
        assertEquals(Money.fromCents(226_667L), p.dailyTargetNeeded)
    }

    @Test
    fun noOffDaysLeavesProgressUntouched() {
        val p = progress(15_000.0, 8_200.0)
        assertSame(p, GoalWorkDays.adjust(p, weekStart, today, emptySet()))
    }

    @Test
    fun offDayGetsNoFillAndNoMinus() {
        val off = setOf(LocalDate.of(2026, 11, 28))
        val rows = WeeklyDayPlan.rows(
            weekStart,
            today,
            mapOf(weekStart to 100_000L),
            WeeklyDayPlan.dailyNorm(Money.fromDollars(6_000.0), 6),
            Money.fromDollars(6_000.0),
            off,
        )
        val saturday = rows.last()
        assertEquals(true, saturday.offDay)
        assertEquals(Money.ZERO, saturday.needed)
        assertEquals(Money.fromDollars(1_000.0), WeeklyDayPlan.dailyNorm(Money.fromDollars(6_000.0), 6))
        // Remaining $5,000 split over Thu + Fri only.
        assertEquals(Money.fromDollars(2_500.0), rows[4].needed)
    }
}
