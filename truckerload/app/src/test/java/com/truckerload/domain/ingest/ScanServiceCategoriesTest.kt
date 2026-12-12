package com.truckerload.domain.ingest

import com.truckerload.domain.model.ScanDocumentCategory
import com.truckerload.domain.model.ScanDocumentFinder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Repair and Expense scan categories, the scan link keys, and the form seeds read from a receipt. */
class ScanServiceCategoriesTest {

    @Test
    fun infersRepairAndExpense() {
        assertEquals(
            ScanDocumentCategory.MAINTENANCE,
            ScanDocumentFinder.infer(null, "shop.pdf", "Repair order 4411\nLabor 2.0 hrs\nParts: oil filter"),
        )
        assertEquals(
            ScanDocumentCategory.EXPENSE,
            ScanDocumentFinder.infer(null, "r.pdf", "Capstone Logistics lumper receipt"),
        )
    }

    @Test
    fun storedValuesRoundTripAndUnknownIsOther() {
        assertEquals(ScanDocumentCategory.MAINTENANCE, ScanDocumentCategory.fromStored("maintenance"))
        assertEquals(ScanDocumentCategory.EXPENSE, ScanDocumentCategory.fromStored("EXPENSE"))
        assertEquals(ScanDocumentCategory.OTHER, ScanDocumentCategory.fromStored("REPAIRS"))
    }

    @Test
    fun linkKeysMatchIos() {
        assertEquals(
            listOf("load", "diesel", "paycheck", "maintenance", "expense"),
            ScanLinkType.entries.map { it.key },
        )
        assertEquals(ScanLinkType.EXPENSE, ScanLinkType.fromKey(" Expense "))
        assertNull(ScanLinkType.fromKey("truck"))
    }

    @Test
    fun lumperSeedIsPendingReimbursement() {
        val seed = ExpenseScanSeed.from("Capstone Logistics\nLumper fee\n12/03/2026\nTotal $185.00")
        assertEquals(18_500L, seed.totalCents)
        assertEquals("lumper", seed.categoryKey)
        assertTrue(seed.reimbursable)
    }

    @Test
    fun tollSeedIsNotReimbursable() {
        val seed = ExpenseScanSeed.from("E-ZPass toll plaza\n12/03/2026\nAmount $14.50")
        assertEquals("tolls", seed.categoryKey)
        assertFalse(seed.reimbursable)
    }

    @Test
    fun repairSeedReadsTotal() {
        val seed = MaintenanceScanSeed.from("Speedco\nOil change\n12/01/2026\nGrand Total $412.30")
        assertEquals(41_230L, seed.totalCents)
    }

    @Test
    fun blankTextGivesEmptySeeds() {
        assertNull(ExpenseScanSeed.from("").totalCents)
        assertNull(MaintenanceScanSeed.from("  ").date)
    }
}
