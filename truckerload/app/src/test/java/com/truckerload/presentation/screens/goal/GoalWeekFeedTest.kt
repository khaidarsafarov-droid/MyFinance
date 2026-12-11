package com.truckerload.presentation.screens.goal

import com.truckerload.domain.goal.PaceStatus
import com.truckerload.domain.goal.WeekYieldSnapshot
import com.truckerload.domain.goal.WeeklyGoalCalculator
import com.truckerload.domain.model.Diesel
import com.truckerload.domain.model.Load
import com.truckerload.domain.money.Money
import com.truckerload.utils.AppTime
import com.truckerload.utils.getCurrentWeekNumberAndYear
import com.truckerload.utils.getMillisForWeek
import com.truckerload.utils.getWeekRange
import com.truckerload.utils.shiftWeekNumberAndYear
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class GoalWeekFeedTest {

    @Test
    fun `current week gross follows loads and stays editable`() = on(LocalDate.of(2026, 12, 3)) {
        val current = getCurrentWeekNumberAndYear()
        val (start, _, _) = getWeekRange(current.first, current.second)
        val feed = assembleGoalWeek(
            inputs(
                loads = listOf(load(start, Money.fromDollars(500.0))),
                goal = 5_000.0,
                sqlYield = WeekYieldSnapshot(Money.fromDollars(800.0), 1.0),
                selectedWeek = null,
            ),
        )
        val progress = feed.progress!!
        assertTrue(feed.viewingCurrentWeek)
        assertEquals(current.first, progress.weekNumber)
        assertEquals(current.second, progress.year)
        assertEquals(Money.fromDollars(500.0), progress.currentGross)
        assertTrue(progress.dailyTargetNeeded.isPositive())
        assertEquals(
            10,
            WeeklyGoalCalculator.displayPercentLabel(progress.currentGross.cents, progress.targetAmount.cents),
        )
    }

    @Test
    fun `a past week shows that weeks loads and ignores the current sql snapshot`() = on(LocalDate.of(2026, 12, 3)) {
        val current = getCurrentWeekNumberAndYear()
        val past = shiftWeekNumberAndYear(current.first, current.second, -1)
        val (pastStart, _, _) = getWeekRange(past.first, past.second)
        val (currentStart, _, _) = getWeekRange(current.first, current.second)
        val feed = assembleGoalWeek(
            inputs(
                loads = listOf(
                    load(pastStart, Money.fromCents(9_999L)),
                    load(currentStart, Money.fromDollars(4_000.0)),
                ),
                goal = 100.0,
                sqlYield = WeekYieldSnapshot(Money.fromDollars(9_000.0), 1.0),
                selectedWeek = past,
                diesel = listOf(
                    diesel(past.first, past.second, 40.0),
                    diesel(current.first, current.second, 90.0),
                    // Stored on the current diesel-card week, but pumped during the past loads week.
                    diesel(current.first, current.second, 15.0).copy(
                        id = 900,
                        addedAt = getMillisForWeek(past.first, past.second),
                    ),
                ),
            ),
        )
        val progress = feed.progress!!
        assertFalse(feed.viewingCurrentWeek)
        assertEquals(past.first, progress.weekNumber)
        assertEquals(past.second, progress.year)
        assertEquals(Money.fromCents(9_999L), progress.currentGross)
        assertEquals(Money.ZERO, progress.dailyTargetNeeded)
        assertEquals(PaceStatus.BEHIND, progress.paceStatus)
        assertEquals(Money.fromDollars(55.0), feed.weekDiesel)
        assertEquals(
            99,
            WeeklyGoalCalculator.displayPercentLabel(progress.currentGross.cents, progress.targetAmount.cents),
        )
        assertEquals(6, feed.tools.history.size)
        val weekBefore = shiftWeekNumberAndYear(past.first, past.second, -1)
        assertEquals(weekBefore.first, feed.tools.history.first().weekNumber)
        assertEquals(weekBefore.second, feed.tools.history.first().year)
    }

    @Test
    fun `a past week that beat the goal is met and the percent is not capped`() = on(LocalDate.of(2026, 12, 3)) {
        val current = getCurrentWeekNumberAndYear()
        val past = shiftWeekNumberAndYear(current.first, current.second, -2)
        val (start, _, _) = getWeekRange(past.first, past.second)
        val progress = assembleGoalWeek(
            inputs(
                loads = listOf(load(start, Money.fromCents(13_000L))),
                goal = 100.0,
                sqlYield = WeekYieldSnapshot(Money.ZERO, 0.0),
                selectedWeek = past,
            ),
        ).progress!!
        assertEquals(PaceStatus.GOAL_MET, progress.paceStatus)
        assertEquals(Money.ZERO, progress.remainingAmount)
        assertEquals(130, WeeklyGoalCalculator.displayPercentLabel(13_000L, 10_000L))
        assertEquals(130f, progress.progressPercent, 0.01f)
    }

    @Test
    fun `work-day adjustment applies to the current week only`() = on(LocalDate.of(2026, 12, 3)) {
        val current = getCurrentWeekNumberAndYear()
        val past = shiftWeekNumberAndYear(current.first, current.second, -1)
        val (pastStart, _, _) = getWeekRange(past.first, past.second)
        val today = LocalDate.of(2026, 12, 3)
        val pastOff = assembleGoalWeek(
            inputs(
                loads = listOf(load(pastStart, Money.fromDollars(100.0))),
                goal = 1_000.0,
                sqlYield = WeekYieldSnapshot(Money.ZERO, 0.0),
                selectedWeek = past,
                offDays = setOf(LocalDate.parse(pastStart)),
            ),
        ).progress!!
        assertEquals(1, pastOff.daysRemainingInWeek)

        val open = assembleGoalWeek(
            inputs(
                loads = emptyList(),
                goal = 1_000.0,
                sqlYield = WeekYieldSnapshot(Money.ZERO, 0.0),
                selectedWeek = null,
            ),
        ).progress!!
        val withTodayOff = assembleGoalWeek(
            inputs(
                loads = emptyList(),
                goal = 1_000.0,
                sqlYield = WeekYieldSnapshot(Money.ZERO, 0.0),
                selectedWeek = null,
                offDays = setOf(today),
            ),
        ).progress!!
        assertTrue(withTodayOff.daysRemainingInWeek < open.daysRemainingInWeek)
    }

    private fun inputs(
        loads: List<Load>,
        goal: Double,
        sqlYield: WeekYieldSnapshot,
        selectedWeek: Pair<Int, Int>?,
        diesel: List<Diesel> = emptyList(),
        offDays: Set<LocalDate> = emptySet(),
    ) = GoalWeekInputs(
        loads = loads,
        goal = goal,
        sqlYield = sqlYield,
        selectedWeek = selectedWeek,
        diesel = diesel,
        offDays = offDays,
    )

    private fun on(date: LocalDate, block: () -> Unit) {
        val previous = AppTime.millis
        AppTime.millis = {
            date.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }
        try {
            block()
        } finally {
            AppTime.millis = previous
        }
    }

    private fun load(date: String, rate: Money) = Load(
        id = date,
        tripId = date,
        date = date,
        totalRate = rate,
        totalMiles = 100.0,
        pointA = "A",
        pointB = "B",
        puCount = 1,
        delCount = 1,
        weekNumber = 0,
        year = 0,
        rawMessage = "",
        parsedAt = 1L,
        updatedAt = 1L,
    )

    private fun diesel(week: Int, year: Int, dollars: Double) = Diesel(
        id = week,
        weekNumber = week,
        year = year,
        weekLabel = "",
        weekStartDate = "",
        weekEndDate = "",
        totalAmount = Money.fromDollars(dollars),
        gallons = null,
        pricePerGallon = null,
        location = null,
        rawExtractedText = "",
        sourceFileName = null,
        addedAt = getMillisForWeek(week, year),
    )
}
