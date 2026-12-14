package com.truckerload.presentation.screens.home

import com.truckerload.domain.filter.LoadFilter
import com.truckerload.domain.model.Load
import com.truckerload.domain.model.Money
import com.truckerload.domain.week.WeekStartDay
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeWeekGroupingTest {
    private fun load(id: String, date: String, rate: Double = 1000.0, miles: Double = 300.0) = Load(
        id = id,
        tripId = "T-$id",
        date = date,
        totalRate = Money.fromDollars(rate),
        totalMiles = miles,
        pointA = "A",
        pointB = "B",
        puCount = 1,
        delCount = 1,
        weekNumber = 1,
        year = 2026,
        rawMessage = "",
        parsedAt = 0L,
        updatedAt = 0L,
    )

    @Test
    fun groupsBySundayWeekWithTotals() {
        val items = HomeWeekGrouping.group(
            listOf(
                load("a", "2026-12-08", 1200.0, 400.0),
                load("b", "2026-12-06", 2055.0, 605.0),
                load("c", "2026-12-04", 1000.0, 300.0),
                load("d", "2026-11-30", 500.0, 100.0),
            ),
            WeekStartDay.SUNDAY,
        )
        val headers = items.filterIsInstance<HomeListItem.WeekHeader>().map { it.group }
        assertEquals(2, headers.size)
        assertEquals("2026-12-06", headers[0].weekStart)
        assertEquals("2026-12-12", headers[0].weekEnd)
        assertEquals(2, headers[0].loadCount)
        assertEquals("2026-11-29", headers[1].weekStart)
        assertEquals(2, headers[1].loadCount)
        assertEquals(905.0, headers[1].totalMiles, 0.01)
        assertEquals(3055.0, headers[1].totalRate, 0.01)
        assertTrue(items[0] is HomeListItem.WeekHeader)
    }

    @Test
    fun mondayWeekStartShiftsBoundary() {
        val items = HomeWeekGrouping.group(listOf(load("a", "2026-12-06")), WeekStartDay.MONDAY)
        val header = items.first() as HomeListItem.WeekHeader
        assertEquals("2026-11-30", header.group.weekStart)
    }

    @Test
    fun appliesOnlyToLongPeriods() {
        assertTrue(HomeWeekGrouping.appliesTo(LoadFilter.THIS_MONTH))
        assertTrue(HomeWeekGrouping.appliesTo(LoadFilter.ALL))
        assertTrue(HomeWeekGrouping.appliesTo(LoadFilter.CALENDAR_WEEK))
        assertFalse(HomeWeekGrouping.appliesTo(LoadFilter.THIS_WEEK))
        assertFalse(HomeWeekGrouping.appliesTo(LoadFilter.DISPUTE))
    }

    @Test
    fun rangeLabelCapitalizesMonths() {
        assertEquals("Dec 6 - Dec 12", HomeWeekGrouping.rangeLabel("2026-12-06", "2026-12-12", Locale.US))
    }
}
