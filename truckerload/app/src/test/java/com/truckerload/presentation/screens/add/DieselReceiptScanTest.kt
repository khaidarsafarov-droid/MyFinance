package com.truckerload.presentation.screens.add

import com.truckerload.domain.money.Money
import com.truckerload.domain.parser.DieselReceiptExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DieselReceiptScanTest {
    @Test
    fun printedTotalIsTheReceiptAmountToTheCent() {
        assertEquals(43802L, DieselReceiptScan.printedTotal("438.02")!!.cents)
        assertNull(DieselReceiptScan.printedTotal(""))
    }

    @Test
    fun invalidPrintedTotalIsFlaggedOnlyWhenTyped() {
        assertFalse(DieselReceiptScan.printedTotalInvalid(""))
        assertTrue(DieselReceiptScan.printedTotalInvalid("abc"))
        assertFalse(DieselReceiptScan.printedTotalInvalid("438.02"))
    }

    @Test
    fun deltaIsPrintedMinusCalculated() {
        assertEquals(1L, DieselReceiptScan.deltaCents(Money.fromDollars(438.02), Money.fromDollars(438.01)))
        assertNull(DieselReceiptScan.deltaCents(null, Money.fromDollars(1.0)))
    }

    @Test
    fun printedTotalWinsOverPumpMath() {
        val state = AddDieselUiState(gallonsText = "112.345", pricePerGallonText = "3.899", printedTotalText = "438.02")
        assertEquals(43802L, state.paidTotal!!.cents)
    }

    @Test
    fun receiptDateIsExtracted() {
        val fields = DieselReceiptExtractor.extract("PILOT #123\n12/09/2026 14:22\nDIESEL 112.345 GAL\n${'$'}3.899/GAL\nTOTAL ${'$'}438.02")
        assertEquals("2026-12-09", fields.date?.take(10))
        assertEquals(438.02, fields.totalAmount!!, 0.001)
    }

    @Test
    fun receiptDateMovesTheDayAndKeepsCurrentWhenMissing() {
        val now = 1_765_000_000_000L
        assertEquals(now, DieselReceiptScan.recordedAtFromReceipt(null, now))
        assertTrue(DieselReceiptScan.recordedAtFromReceipt("2026-12-09", now) != now)
    }
}
