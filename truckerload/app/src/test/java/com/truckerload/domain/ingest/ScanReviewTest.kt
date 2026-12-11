package com.truckerload.domain.ingest

import com.truckerload.domain.model.ScanDocumentCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

/** Same cases as iOS `ScanReviewTests`. */
class ScanReviewTest {
    private val noon = LocalDate.of(2026, 12, 11).atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun review(text: String, kind: ReceiptKind) = ScanReview.of(ReceiptParsingEngine.read(text, kind, noon, ZoneOffset.UTC))

    private fun ScanReview.badges() = fields.associate { it.key to it.badge }

    @Test
    fun labeledDieselIsConfirmedWithMediumGallons() {
        val r = review("PILOT\nDATE: 12/09/2026\nDIESEL 112.345 GAL @ \$3.899/GAL\nFUEL TOTAL \$438.02", ReceiptKind.DIESEL)
        assertEquals("fill_date", r.dateRole)
        assertEquals(
            mapOf(
                "date" to ReviewBadge.CONFIRMED,
                "totalCents" to ReviewBadge.CONFIRMED,
                "gallonsMilli" to ReviewBadge.CHECK,
                "ppgMilli" to ReviewBadge.CHECK,
            ),
            r.badges(),
        )
        assertTrue(r.missing.isEmpty())
    }

    @Test
    fun pumpDisplayWithoutDateMissesTheDate() {
        val r = review("GALLONS\n45.230\nPRICE/GAL\n\$3.899", ReceiptKind.DIESEL)
        assertEquals(listOf("date"), r.missing)
    }

    @Test
    fun pickupOnlyLoadAsksToConfirmDelivery() {
        val r = review("Pickup: 12/10/2026 Dallas, TX", ReceiptKind.LOAD)
        assertEquals("delivery_date", r.dateRole)
        assertEquals(ReviewBadge.CHECK, r.badges()["date"])
        assertTrue(r.needsDeliveryConfirm)
    }

    @Test
    fun deliveredLoadIsConfirmed() {
        val r = review("PU 12/09/2026\nDEL 12/11/2026", ReceiptKind.LOAD)
        assertEquals(ReviewBadge.CONFIRMED, r.badges()["date"])
        assertFalse(r.needsDeliveryConfirm)
    }

    @Test
    fun paycheckWithoutNetMissesNetAndWeek() {
        val r = review("Hello", ReceiptKind.PAYCHECK)
        assertEquals("week_ending", r.dateRole)
        assertEquals(listOf("weekEndDate", "netCents"), r.missing)
    }

    @Test
    fun otherPapersHaveNoFields() {
        val r = ScanReview.of(ReceiptReading(ScanReview.kindFor(ScanDocumentCategory.TRUCK)))
        assertNull(r.dateRole)
        assertTrue(r.fields.isEmpty())
    }

    @Test
    fun duplicateKeysComeFromTheBusinessDateAndAmount() {
        val diesel = review("PILOT\nDATE: 12/09/2026\nDIESEL 112.345 GAL @ \$3.899/GAL\nFUEL TOTAL \$438.02", ReceiptKind.DIESEL)
        assertEquals("2026-12-09", diesel.businessDate)
        assertEquals(43_802L, diesel.amountCents)
        val load = review("Pickup: 12/10/2026 Dallas, TX", ReceiptKind.LOAD)
        assertNull(load.amountCents)
    }
}
