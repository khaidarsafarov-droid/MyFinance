package com.truckerload.domain.model

import com.truckerload.domain.money.Money
import com.truckerload.domain.week.WeekStartDay
import com.truckerload.utils.getWeekNumberAndYearFromTimestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class DieselCalendarYearTest {

    @Test
    fun lateDecemberFillStaysInThatCalendarYear() {
        val zone = ZoneId.of("America/New_York")
        val pumped = LocalDate.of(2025, 12, 28).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        val (_, weekYear) = getWeekNumberAndYearFromTimestamp(pumped, WeekStartDay.SUNDAY)
        assertEquals(2026, weekYear)
        assertEquals(2025, DieselCalendarYear.of(pumped, zone))

        val fill = diesel(storedYear = weekYear, addedAt = pumped).copy(fillDate = "2025-12-28")
        assertEquals(listOf(fill), DieselCalendarYear.inYear(listOf(fill), 2025))
        assertTrue(DieselCalendarYear.inYear(listOf(fill), 2026).isEmpty())
    }

    private fun diesel(storedYear: Int, addedAt: Long) = Diesel(
        id = 1,
        weekNumber = 1,
        year = storedYear,
        weekLabel = "",
        weekStartDate = "",
        weekEndDate = "",
        totalAmount = Money.fromDollars(80.0),
        gallons = 20.0,
        pricePerGallon = null,
        location = null,
        rawExtractedText = "",
        sourceFileName = null,
        addedAt = addedAt,
    )
}
