package com.truckerload.domain.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class LoadBusinessDateTest {
    private val today = LocalDate.of(2026, 12, 11)
    private val ref = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    @Test
    fun deliveryDateWinsOverPickup() {
        val text = """
            Rate Confirmation
            Pickup: ABC Foods, Allentown, PA
            Date: 12/10/2026 08:00
            Delivery: XYZ Market, Dallas, TX
            Date: 12/14/2026 14:00
            Rate: ${'$'}2,400.00
        """.trimIndent()
        assertEquals("2026-12-14", DeliveryDateFinder.find(text, ref, today))
        val result = LoadBusinessDate.resolve(text, draftDate = "2026-12-10", referenceMillis = ref, today = today)
        assertEquals("2026-12-14", result.date)
        assertFalse(result.pickupOnly)
    }

    @Test
    fun lastDeliveryStopWins() {
        val text = """
            Pickup 12/08/2026 Reading, PA
            Stop 2 Delivery 12/09/2026 Columbus, OH
            Stop 3 Delivery 12/11/2026 Chicago, IL
        """.trimIndent()
        assertEquals("2026-12-11", DeliveryDateFinder.find(text, ref, today))
    }

    @Test
    fun pickupOnlyDocumentKeepsDraftAndFlagsIt() {
        val text = """
            Pickup: ABC Foods, Allentown, PA
            Date: 12/10/2026 08:00
            Rate: ${'$'}1,800.00
        """.trimIndent()
        assertEquals("", DeliveryDateFinder.find(text, ref, today))
        val result = LoadBusinessDate.resolve(text, draftDate = "2026-12-10", referenceMillis = ref, today = today)
        assertEquals("2026-12-10", result.date)
        assertTrue(result.pickupOnly)
    }

    @Test
    fun implausibleDeliveryBeforePickupIsIgnored() {
        val text = """
            Pickup: ABC Foods
            Date: 12/10/2026
            Delivery: XYZ Market
            Date: 12/01/2026
        """.trimIndent()
        val result = LoadBusinessDate.resolve(text, draftDate = "2026-12-10", referenceMillis = ref, today = today)
        assertEquals("2026-12-10", result.date)
    }

    @Test
    fun instructionLinesWithoutDateAreSkipped() {
        val text = """
            Pickup: ABC Foods
            Date: 12/10/2026
            Delivery instructions: call 1 hour ahead
            Consignee: XYZ Market
            12/12/2026 07:30
        """.trimIndent()
        assertEquals("2026-12-12", DeliveryDateFinder.find(text, ref, today))
    }
}
