package com.truckerload.domain.maintenance

import com.truckerload.domain.model.MaintenanceArchiveEntry
import com.truckerload.domain.money.Money
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class MaintenanceCostSummaryTest {

    @Test
    fun splitsYearAndMonth_andDividesByJournalMiles() {
        val entries = listOf(
            entry("2026-12-02", 100.0),
            entry("2026-03-01", 50.0),
            entry("2025-12-01", 999.0),
        )
        val summary = MaintenanceCostSummaries.from(entries, LocalDate.of(2026, 12, 8), yearMiles = 1_000.0)
        assertEquals(15_000L, summary.yearCents)
        assertEquals(10_000L, summary.monthCents)
        assertEquals(0.15, summary.dollarsPerMile, 0.0001)
    }

    @Test
    fun perMile_isZeroWhenThereAreNoMiles() {
        val summary = MaintenanceCostSummaries.from(emptyList(), LocalDate.of(2026, 1, 1), yearMiles = 0.0)
        assertEquals(0.0, summary.dollarsPerMile, 0.0)
    }

    private fun entry(date: String, dollars: Double) = MaintenanceArchiveEntry(
        serviceDate = date,
        description = "Oil",
        amount = Money.fromDollars(dollars),
    )
}
