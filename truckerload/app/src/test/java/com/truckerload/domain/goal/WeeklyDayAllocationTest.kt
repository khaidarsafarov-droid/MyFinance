package com.truckerload.domain.goal

import com.truckerload.domain.model.Load
import com.truckerload.domain.model.Stop
import com.truckerload.domain.model.StopType
import com.truckerload.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class WeeklyDayAllocationTest {

    @Test
    fun ownerScreenshotLoad_splitsEvenlyOverFourDays() {
        val load = ownerLoad()
        val byDate = WeeklyDayAllocation.centsByDate(load)
        val start = LocalDate.of(2026, 11, 29)
        val expectedDays = (0L..3L).map { start.plusDays(it) }
        assertEquals(expectedDays, byDate.keys.toList())
        assertTrue(byDate.values.all { it == 202_073L })
        assertEquals(808_292L, byDate.values.sum())
        val weekStart = start
        val weekEnd = start.plusDays(6)
        val inWeek = WeeklyDayAllocation.centsByDateInRange(listOf(load), weekStart, weekEnd)
        val norm = WeeklyDayPlan.dailyNorm(Money.fromCents(1_500_000L))
        assertEquals(Money.fromCents(214_286L), norm)
        val rows = WeeklyDayPlan.rows(
            weekStart = weekStart,
            today = start,
            grossCentsByDate = inWeek,
            dailyPlanNorm = norm,
            targetAmount = Money.fromCents(1_500_000L),
        )
        assertEquals(Money.fromCents(202_073L), rows[0].gross)
        assertEquals(94, rows[0].planPercent)
        assertEquals(DayPlanStatus.TODAY, rows[0].status)
        rows.subList(1, 4).forEach { row ->
            assertEquals(DayPlanStatus.FUTURE_BOOKED, row.status)
            assertEquals(Money.fromCents(202_073L), row.gross)
            assertEquals(94, row.planPercent)
        }
        assertEquals(listOf(230_570L, 230_569L, 230_569L), rows.subList(4, 7).map { it.needed.cents })
        rows.subList(4, 7).forEach { assertEquals(DayPlanStatus.FUTURE, it.status) }
        val displayed = rows.sumOf { if (it.status == DayPlanStatus.FUTURE) it.needed.cents else it.gross.cents }
        assertEquals(1_500_000L, displayed)
    }

    @Test
    fun remainderCentsGoToFirstDays() {
        val load = sample(date = "2026-11-29", finish = "2026-11-30", cents = 5)
        val byDate = WeeklyDayAllocation.centsByDate(load)
        assertEquals(3L, byDate[LocalDate.of(2026, 11, 29)])
        assertEquals(2L, byDate[LocalDate.of(2026, 11, 30)])
        assertEquals(5L, byDate.values.sum())
    }

    @Test
    fun cancelledLoad_occupiesOnlyPickupDay() {
        val load = sample(
            date = "2026-11-29",
            finish = "2026-12-02",
            cents = 50_000,
            cancelled = true,
        )
        val byDate = WeeklyDayAllocation.centsByDate(load)
        assertEquals(mapOf(LocalDate.of(2026, 11, 29) to 50_000L), byDate)
    }

    @Test
    fun finishBeforeStart_countsAsOneDay() {
        val load = sample(date = "2026-11-29", finish = "2026-11-27", cents = 10_000)
        val byDate = WeeklyDayAllocation.centsByDate(load)
        assertEquals(mapOf(LocalDate.of(2026, 11, 29) to 10_000L), byDate)
    }

    @Test
    fun missingDate_isSkipped() {
        val load = sample(date = "", finish = null, cents = 10_000)
        assertTrue(WeeklyDayAllocation.centsByDate(load).isEmpty())
    }

    @Test
    fun rangeIsCappedAt62Days() {
        val load = sample(date = "2026-01-01", finish = "2026-12-31", cents = 62)
        val days = WeeklyDayAllocation.loadActiveDates(load)
        assertEquals(62, days.size)
        assertEquals(LocalDate.of(2026, 1, 1), days.first())
        assertEquals(LocalDate.of(2026, 3, 3), days.last())
        assertEquals(62L, WeeklyDayAllocation.centsByDate(load).values.sum())
    }

    @Test
    fun overlappingLoadsAddShares() {
        val first = sample(date = "2026-11-29", finish = "2026-11-30", cents = 100)
        val second = sample(id = "id-2", date = "2026-11-30", finish = "2026-11-30", cents = 40)
        val byDate = WeeklyDayAllocation.centsByDate(listOf(first, second))
        assertEquals(50L, byDate[LocalDate.of(2026, 11, 29)])
        assertEquals(90L, byDate[LocalDate.of(2026, 11, 30)])
    }

    private fun ownerLoad(): Load = sample(
        date = "2026-11-29",
        finish = "2026-12-02",
        cents = 808_292,
        stops = listOf(
            stop(StopType.PU, "2026-11-29 08:00"),
            stop(StopType.DEL, "2026-12-02 16:00"),
        ),
    )

    private fun sample(
        id: String = "id-1",
        date: String,
        finish: String?,
        cents: Long,
        cancelled: Boolean = false,
        stops: List<Stop> = emptyList(),
    ): Load = Load(
        id = id,
        tripId = "T-1",
        date = date,
        totalRate = Money.fromCents(cents),
        totalMiles = 100.0,
        pointA = "A",
        pointB = "B",
        puCount = 1,
        delCount = 1,
        weekNumber = 49,
        year = 2026,
        rawMessage = "",
        parsedAt = 1L,
        updatedAt = 1L,
        actualFinishDate = finish,
        stops = stops,
        isCancelled = cancelled,
    )

    private fun stop(type: StopType, scheduledTime: String) = Stop(
        id = type.name.hashCode() + scheduledTime.hashCode(),
        loadId = "id-1",
        stopNumber = 1,
        type = type,
        puNumber = null,
        note = null,
        scheduledTime = scheduledTime,
        timezone = "EST",
        facilityCode = "",
        fullAddress = "City, ST",
        city = "City",
        state = "ST",
        zip = "",
    )
}
