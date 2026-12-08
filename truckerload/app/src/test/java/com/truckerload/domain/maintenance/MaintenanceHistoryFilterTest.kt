package com.truckerload.domain.maintenance

import com.truckerload.domain.model.MaintenanceArchiveEntry
import com.truckerload.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Test

class MaintenanceHistoryFilterTest {

    @Test
    fun keepsTheYearCategoryAndSearchThatAreOnScreen() {
        val entries = listOf(
            line("2026-03-01", "Oil change", "oil", "warranty 1 year"),
            line("2026-08-01", "Tires", "tires", null),
            line("2025-03-01", "Oil change", "oil", null),
        )
        val shown = MaintenanceHistoryFilter.apply(entries, year = 2026, category = "oil", query = "warrant")
        assertEquals(listOf("2026-03-01"), shown.map { it.serviceDate })
    }

    private fun line(date: String, name: String, category: String, notes: String?) = MaintenanceArchiveEntry(
        serviceDate = date,
        serviceName = name,
        description = name,
        amount = Money.fromDollars(10.0),
        category = category,
        notes = notes,
    )
}
