@file:Suppress("ktlint")

package com.truckerload.presentation.screens.map

import com.truckerload.domain.ratemap.RateMapDirection
import com.truckerload.domain.ratemap.RateMapLoad
import com.truckerload.domain.ratemap.RateMapPeriod
import com.truckerload.domain.ratemap.RateMapPrefs
import com.truckerload.presentation.components.StateRating
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class RateMapViewTest {
    private val today = LocalDate.parse("2026-12-11")
    private val loads = listOf(
        RateMapLoad("1", "2026-11-03", "IL", "OH", 300_000, 1000.0),
        RateMapLoad("2", "2026-11-04", "IL", "OH", 300_000, 1000.0),
        RateMapLoad("3", "2026-11-05", "IL", "QC", 300_000, 1000.0),
    )

    @Test
    fun emptyMonth_widensToQuarter_onOpen() {
        val v = RateMapView.build(loads, RateMapPrefs(), userPicked = false, today = today, weekStart = DayOfWeek.MONDAY)
        assertEquals(RateMapPeriod.QUARTER, v.period)
        assertEquals(RateMapPeriod.MONTH, v.widenedFrom)
        assertEquals(3, v.result.tripCount)
        assertEquals(StateRating.NEUTRAL, v.metrics.single().rating)
    }

    @Test
    fun tappedPeriod_isKeptEvenWhenEmpty() {
        val v = RateMapView.build(loads, RateMapPrefs(period = RateMapPeriod.WEEK), userPicked = true, today = today, weekStart = DayOfWeek.MONDAY)
        assertEquals(RateMapPeriod.WEEK, v.period)
        assertNull(v.widenedFrom)
        assertEquals(0, v.result.tripCount)
    }

    @Test
    fun inbound_excludesCrossBorder_andSelectsOnlyStatesWithTrips() {
        val prefs = RateMapPrefs(direction = RateMapDirection.INBOUND, period = RateMapPeriod.QUARTER, selectedState = "TX")
        val v = RateMapView.build(loads, prefs, userPicked = true, today = today, weekStart = DayOfWeek.MONDAY)
        assertEquals(2, v.result.tripCount)
        assertEquals(1, v.result.excludedCount)
        assertEquals(StateRating.LOW_DATA, v.metrics.single().rating)
        assertNull(v.selectedCode)
    }
}
