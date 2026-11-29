package com.truckerload.domain.goal

import com.truckerload.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class WeeklyDayPlanTest {

    private val goal = Money.fromCents(700_000L)
    private val norm = WeeklyDayPlan.dailyNorm(goal)

    @Test
    fun dailyNorm_isTargetDividedBySevenHalfUp() {
        assertEquals(Money.fromCents(100_000L), WeeklyDayPlan.dailyNorm(Money.fromCents(700_000L)))
        // 1,500,000 / 7 half-up is 214,286¢, not truncating 214,285¢.
        assertEquals(Money.fromCents(214_286L), WeeklyDayPlan.dailyNorm(Money.fromCents(1_500_000L)))
    }

    @Test
    fun sundayWeek_todayIsFirst_restAreFutureNeeded() {
        val sunday = LocalDate.of(2026, 10, 18)
        val rows = WeeklyDayPlan.rows(
            weekStart = sunday,
            today = sunday,
            grossCentsByDate = mapOf(sunday to 99_090L),
            dailyPlanNorm = Money.fromCents(171_559L),
            targetAmount = Money.fromCents(1_300_000L),
        )

        assertEquals(7, rows.size)
        assertEquals(sunday, rows.first().date)
        assertEquals(LocalDate.of(2026, 10, 24), rows.last().date)
        assertEquals(DayPlanStatus.TODAY, rows.first().status)
        assertEquals(Money.fromCents(99_090L), rows.first().gross)
        rows.drop(1).forEach { row ->
            assertEquals(DayPlanStatus.FUTURE, row.status)
            assertEquals(Money.ZERO, row.gross)
        }
    }

    @Test
    fun mondayWeek_marksPastMetMissedTodayBookedAndFuture() {
        val monday = LocalDate.of(2026, 10, 19)
        val wednesday = LocalDate.of(2026, 10, 21)
        val friday = LocalDate.of(2026, 10, 23)
        val rows = WeeklyDayPlan.rows(
            weekStart = monday,
            today = wednesday,
            grossCentsByDate = mapOf(
                monday to 200_000L,
                monday.plusDays(1) to 10_000L,
                wednesday to 50_000L,
                friday to 80_000L,
            ),
            dailyPlanNorm = Money.fromCents(171_559L),
            targetAmount = Money.fromCents(1_300_000L),
        )

        assertEquals(DayPlanStatus.PAST_MET, rows[0].status)
        assertEquals(DayPlanStatus.PAST_MISSED, rows[1].status)
        assertEquals(DayPlanStatus.TODAY, rows[2].status)
        assertEquals(50_000L, rows[2].gross.cents)
        assertEquals(DayPlanStatus.FUTURE, rows[3].status)
        assertEquals(DayPlanStatus.FUTURE_BOOKED, rows[4].status)
        assertEquals(80_000L, rows[4].gross.cents)
        assertEquals(DayPlanStatus.FUTURE, rows[5].status)
        assertEquals(DayPlanStatus.FUTURE, rows[6].status)
    }

    @Test
    fun pastDayStatus_usesStableNormNotRemainderPace() {
        val monday = LocalDate.of(2026, 10, 19)
        val wednesday = LocalDate.of(2026, 10, 21)
        val earned = 100_000L
        val rows = WeeklyDayPlan.rows(
            weekStart = monday,
            today = wednesday,
            grossCentsByDate = mapOf(monday to earned),
            dailyPlanNorm = norm,
            targetAmount = goal,
        )
        assertEquals(DayPlanStatus.PAST_MET, rows[0].status)
        val leftoverNormWouldMiss = WeeklyDayPlan.rows(
            weekStart = monday,
            today = wednesday,
            grossCentsByDate = mapOf(monday to earned),
            dailyPlanNorm = Money.fromCents(500_000L),
            targetAmount = goal,
        )
        assertEquals(DayPlanStatus.PAST_MISSED, leftoverNormWouldMiss[0].status)
    }

    @Test
    fun percentRoundsHalfUpAndZeroNeedStaysZero() {
        assertEquals(58, WeeklyDayPlan.percentOf(Money.fromCents(99_090L), Money.fromCents(171_559L)))
        assertEquals(0, WeeklyDayPlan.percentOf(Money.ZERO, Money.ZERO))
        assertEquals(100, WeeklyDayPlan.percentOf(Money.fromCents(1L), Money.ZERO))
    }
}
