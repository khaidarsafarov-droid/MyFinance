package com.truckerload.presentation.screens.home

import com.truckerload.domain.filter.LoadFilter
import com.truckerload.domain.filter.LoadFilterUseCase
import com.truckerload.domain.model.Load
import com.truckerload.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeDateRangeTest {
    private fun load(id: String, date: String) = Load(
        id = id,
        tripId = "T-$id",
        date = date,
        totalRate = Money.fromDollars(1000.0),
        totalMiles = 300.0,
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
    fun firstTapStartsRangeSecondTapCompletesItInEitherOrder() {
        val (s1, e1) = nextRangeSelection(null, null, "2026-12-10")
        assertEquals("2026-12-10", s1)
        assertNull(e1)
        assertEquals("2026-12-03" to "2026-12-10", nextRangeSelection(s1, e1, "2026-12-03"))
        assertEquals("2026-12-10" to "2026-12-14", nextRangeSelection(s1, e1, "2026-12-14"))
    }

    @Test
    fun thirdTapStartsOver() {
        assertEquals("2026-12-20" to null, nextRangeSelection("2026-12-03", "2026-12-10", "2026-12-20"))
    }

    @Test
    fun dateRangeFilterKeepsLoadsInsideInclusiveRange() {
        val loads = listOf(
            load("before", "2026-12-01"),
            load("start", "2026-12-03"),
            load("middle", "2026-12-08"),
            load("end", "2026-12-14"),
            load("after", "2026-12-20"),
        )
        val filtered = LoadFilterUseCase().filterLoads(
            loads = loads,
            filter = LoadFilter.DATE_RANGE,
            searchQuery = "",
            selectedDate = null,
            selectedWeekStart = "2026-12-03",
            selectedWeekEnd = "2026-12-14",
            selectedYear = null,
        )
        assertEquals(listOf("end", "middle", "start"), filtered.map { it.id })
    }

    @Test
    fun weekGroupingAppliesToDateRanges() {
        assertTrue(HomeWeekGrouping.appliesTo(LoadFilter.DATE_RANGE))
    }

    @Test
    fun rangeLabelIsCapitalized() {
        val label = HomeWeekGrouping.rangeLabel("2026-12-03", "2026-12-14", java.util.Locale.US)
        assertEquals("Dec 3 - Dec 14", label)
    }
}
