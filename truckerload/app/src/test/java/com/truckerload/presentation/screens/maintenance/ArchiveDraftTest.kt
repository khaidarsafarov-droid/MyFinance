package com.truckerload.presentation.screens.maintenance

import com.truckerload.domain.maintenance.MaintenanceVisits
import com.truckerload.domain.model.MaintenanceArchiveEntry
import com.truckerload.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchiveDraftTest {

    private fun draft(vararg items: Pair<String, String>) = ArchiveDraft(
        serviceName = "Love's",
        serviceDate = "2026-12-01",
        lines = items.map { (name, price) -> ArchiveLineDraft(description = name, amount = price) },
    )

    @Test
    fun visitTotalIsTheSumOfEveryItemPrice() {
        val d = draft("Oil change" to "250.50", "Oil filter" to "43.12", "Wipers" to "19.99")
        assertEquals(313.61, d.lineTotal(), 0.0)
        assertEquals(31_361L, d.totalMoney().cents)
    }

    @Test
    fun totalIsExactInCentsWhereDoublesDrift() {
        val d = draft("a" to "0.10", "b" to "0.20", "c" to "0.30")
        assertEquals(60L, d.totalMoney().cents)
        assertEquals(0.6, d.lineTotal(), 0.0)
    }

    @Test
    fun commaDecimalsAndManyItemsWork() {
        val items = (1..50).map { "Item $it" to "1,50" }.toTypedArray()
        assertEquals(75.0, draft(*items).lineTotal(), 0.0)
    }

    @Test
    fun blankRowsAreIgnoredAndBadPricesCountAsZeroUntilFixed() {
        val d = draft("" to "", "Tires" to "100", "Broken" to "abc", "Refund" to "-5")
        assertEquals(100.0, d.lineTotal(), 0.0)
        assertEquals("invalid_amount", d.validationError())
    }

    @Test
    fun emptyVisitIsRejected() {
        assertEquals("empty_lines", draft("" to "").validationError())
        assertTrue(draft("" to "").toEntries().isEmpty())
    }

    @Test
    fun savedEntriesCarryEachItemsOwnPriceAndTheirTotalMatches() {
        val d = draft("Oil" to "80", "Filter" to "20.25")
        val entries = d.toEntries(now = 1_700_000_000_000L)
        assertEquals(listOf("Oil", "Filter"), entries.map { it.description })
        assertEquals(listOf(8_000L, 2_025L), entries.map { it.amount.cents })
        assertTrue(entries.all { it.createdAt == 1_700_000_000_000L && it.serviceName == "Love's" })
        assertEquals(d.totalMoney().cents, entries.sumOf { it.amount.cents })
    }

    @Test
    fun editingKeepsTheVisitIdentityAndItsItems() {
        val created = 1_700_000_000_000L
        val saved = listOf(
            entry(1, "Oil", 8_000, created, photo = "/files/receipts/old.jpg"),
            entry(2, "Filter", 2_025, created, photo = "/files/receipts/old.jpg"),
        )
        val visit = MaintenanceVisits.group(saved).single()

        val edit = ArchiveDraft.fromVisit(visit)
        assertTrue(edit.isEditing)
        assertEquals(listOf(1L, 2L), edit.editingIds)
        assertEquals(created, edit.createdAt)
        assertEquals("80.00", edit.lines[0].amount)
        assertEquals("/files/receipts/old.jpg", edit.photoPath)

        val changed = edit.copy(lines = edit.lines + ArchiveLineDraft("Wipers", "15"))
        val out = changed.toEntries(now = 99L)
        assertEquals(3, out.size)
        assertTrue(out.all { it.createdAt == created })
        assertEquals(11_525L, out.sumOf { it.amount.cents })
        assertTrue(out.all { it.photoPath == "/files/receipts/old.jpg" })
    }

    @Test
    fun newDraftIsNotEditingAndHasNoPhotos() {
        val d = ArchiveDraft()
        assertFalse(d.isEditing)
        assertTrue(d.photoPaths.isEmpty())
        assertNull(d.photoPath)
    }

    private fun entry(id: Long, name: String, cents: Long, created: Long, photo: String? = null) =
        MaintenanceArchiveEntry(
            id = id,
            serviceName = "Love's",
            serviceDate = "2026-12-01",
            description = name,
            amount = Money.fromCents(cents),
            photoPath = photo,
            createdAt = created,
        )
}
