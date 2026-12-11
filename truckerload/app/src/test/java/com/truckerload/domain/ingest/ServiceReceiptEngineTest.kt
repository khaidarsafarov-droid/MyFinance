package com.truckerload.domain.ingest

import com.truckerload.domain.finance.ExpenseCategory
import com.truckerload.domain.parser.FieldConfidence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Same cases as iOS `ServiceReceiptEngineTests`. */
class ServiceReceiptEngineTest {
    @Test
    fun labeledTotalIsConfirmedAndLooseTotalIsCheck() {
        val labeled = ServiceReceiptEngine.read("SHOP\nDate: 2026-12-01\nGrand Total $50.00", ServiceKind.MAINTENANCE)
        assertEquals(FieldConfidence.HIGH, labeled.confidence["totalCents"])
        val loose = ServiceReceiptEngine.read("SHOP\n2026-12-01\nFilter $12.00\n$50.00", ServiceKind.MAINTENANCE)
        assertEquals("5000", loose["totalCents"])
        assertEquals(FieldConfidence.MEDIUM, loose.confidence["totalCents"])
    }

    @Test
    fun maintenanceNeverGuessesAnExpenseCategory() {
        val reading = ServiceReceiptEngine.read("Truck wash bay repair\nTotal 80.00", ServiceKind.MAINTENANCE)
        assertNull(reading["category"])
    }

    @Test
    fun lumperWinsOverOtherWords() {
        assertEquals(ExpenseCategory.LUMPER, ServiceReceiptEngine.category("Lumper fee, parking lot B"))
        assertEquals(ExpenseCategory.TOLLS, ServiceReceiptEngine.category("NJ Turnpike toll"))
        assertNull(ServiceReceiptEngine.category("Coffee and snacks"))
    }
}
