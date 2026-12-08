package com.truckerload.presentation.screens.add

import org.junit.Assert.assertEquals
import org.junit.Test

class PaycheckDepositEditTest {

    @Test
    fun changingTheDepositClockKeepsTheSelectedReportingWeek() {
        val selected = PaycheckDepositEdit(
            weekNumber = 48,
            year = 2025,
            recordedAtMillis = 1_764_000_000_000L,
        )
        val today = selected.withRecordedAt(1_766_000_000_000L)

        assertEquals(48, today.weekNumber)
        assertEquals(2025, today.year)
        assertEquals(1_766_000_000_000L, today.recordedAtMillis)
    }
}
