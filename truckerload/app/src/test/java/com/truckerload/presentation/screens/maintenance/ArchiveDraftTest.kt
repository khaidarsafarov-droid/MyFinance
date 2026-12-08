package com.truckerload.presentation.screens.maintenance

import com.truckerload.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchiveDraftTest {

    @Test
    fun validation_requiresNamedPricedLines() {
        assertEquals("empty_lines", ArchiveDraft().validationError())
        assertEquals(
            "empty_description",
            ArchiveDraft(lines = listOf(ArchiveLineDraft(amount = "10"))).validationError(),
        )
        assertEquals(
            "invalid_amount",
            ArchiveDraft(lines = listOf(ArchiveLineDraft(description = "Oil", amount = "x"))).validationError(),
        )
        assertNull(
            ArchiveDraft(
                lines = listOf(
                    ArchiveLineDraft(description = "Oil", amount = "80.50"),
                    ArchiveLineDraft(),
                ),
            ).validationError(),
        )
    }

    @Test
    fun toEntries_savesEachLineWithSharedShopAndTotal() {
        val draft = ArchiveDraft(
            serviceName = "Love's",
            serviceDate = "2026-08-25",
            lines = listOf(
                ArchiveLineDraft("VALVE ADJUSTMENT", "500.00"),
                ArchiveLineDraft("OIL FILTER", "43.12"),
                ArchiveLineDraft(),
            ),
        )
        assertEquals(543.12, draft.lineTotal(), 0.01)
        val entries = draft.toEntries(createdAt = 42L)
        assertEquals(2, entries.size)
        assertTrue(entries.all { it.serviceName == "Love's" })
        assertTrue(entries.all { it.serviceDate == "2026-08-25" })
        assertTrue(entries.all { it.createdAt == 42L })
        assertEquals("VALVE ADJUSTMENT", entries[0].description)
        assertEquals(Money.fromDollars(500.0), entries[0].amount)
        assertEquals(Money.fromDollars(43.12), entries[1].amount)
    }

    @Test
    fun fromVisit_keepsCreatedAtAndIds_soAnEditStaysOneVisit() {
        val entries = listOf(
            com.truckerload.domain.model.MaintenanceArchiveEntry(
                id = 3L,
                serviceName = "Highway Truck Stop",
                serviceDate = "2026-08-01",
                description = "Oil",
                amount = Money.fromDollars(80.0),
                photoPath = "/tmp/receipt.jpg",
                createdAt = 99L,
            ),
            com.truckerload.domain.model.MaintenanceArchiveEntry(
                id = 4L,
                serviceName = "Highway Truck Stop",
                serviceDate = "2026-08-01",
                description = "Filter",
                amount = Money.fromDollars(20.0),
                photoPath = "/tmp/receipt.jpg",
                createdAt = 99L,
            ),
        )
        val draft = ArchiveDraft.fromVisit(entries)
        assertEquals(listOf(3L, 4L), draft.editingIds)
        assertEquals(99L, draft.preservedCreatedAt)
        val saved = draft.toEntries()
        assertTrue(saved.all { it.createdAt == 99L })
        assertEquals(listOf("Oil", "Filter"), saved.map { it.description })
    }

    @Test
    fun archiveLineAmount_formatsMoneyCents() {
        assertEquals("$43.12", formatArchiveLineAmount(Money.fromDollars(43.12)))
        assertEquals("$1,250.00", formatArchiveLineAmount(Money.fromCents(125_000)))
    }
}
