package com.truckerload.presentation.screens.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapPeriodTest {

    @Test
    fun defaultWeekWidensToMonthWhenTheWeekIsEmpty() {
        val choice = chooseMapPeriod(
            requested = MapPeriod.WEEK,
            userChosen = false,
            weekReports = 0,
            monthReports = 2,
            yearReports = 5,
        )
        assertEquals(MapPeriod.MONTH, choice.period)
        assertTrue(choice.widenedFromEmptyWeek)
    }

    @Test
    fun defaultWeekWidensToYearWhenMonthIsAlsoEmpty() {
        val choice = chooseMapPeriod(
            requested = MapPeriod.WEEK,
            userChosen = false,
            weekReports = 0,
            monthReports = 0,
            yearReports = 3,
        )
        assertEquals(MapPeriod.YEAR, choice.period)
        assertTrue(choice.widenedFromEmptyWeek)
    }

    @Test
    fun defaultWeekStaysWhenItHasLoads() {
        val choice = chooseMapPeriod(
            requested = MapPeriod.WEEK,
            userChosen = false,
            weekReports = 1,
            monthReports = 4,
            yearReports = 9,
        )
        assertEquals(MapPeriod.WEEK, choice.period)
        assertFalse(choice.widenedFromEmptyWeek)
    }

    @Test
    fun chosenEmptyWeekIsNotWidened() {
        val choice = chooseMapPeriod(
            requested = MapPeriod.WEEK,
            userChosen = true,
            weekReports = 0,
            monthReports = 4,
            yearReports = 9,
        )
        assertEquals(MapPeriod.WEEK, choice.period)
        assertFalse(choice.widenedFromEmptyWeek)
    }

    @Test
    fun noLoadsStaysOnWeekWithoutAHint() {
        val choice = chooseMapPeriod(
            requested = MapPeriod.WEEK,
            userChosen = false,
            weekReports = 0,
            monthReports = 0,
            yearReports = 0,
        )
        assertEquals(MapPeriod.WEEK, choice.period)
        assertFalse(choice.widenedFromEmptyWeek)
    }
}
