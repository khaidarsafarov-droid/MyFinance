package com.truckerload.presentation.screens.home

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeMonthPickerLogicTest {

    @Test
    fun yearBounds_followJournalHistoryAndATenYearReserve() {
        val bounds = monthPickerYearBounds(
            availableYears = listOf(2019, 2022, 2024),
            todayYear = 2026,
            initialYear = 2025,
        )
        assertEquals(2019, bounds.first)
        assertEquals(2026, bounds.last)
    }

    @Test
    fun yearBounds_withoutHistory_keepTenYearReserveAndInitialYear() {
        val bounds = monthPickerYearBounds(
            availableYears = emptyList(),
            todayYear = 2026,
            initialYear = 2014,
        )
        assertEquals(2014, bounds.first)
        assertEquals(2026, bounds.last)
    }
}
