package com.truckerload.domain.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class LoadReviewAnalyzerTest {

    private val today = LocalDate.of(2026, 11, 18)

    private fun review(text: String, draft: LoadDraftFields = LoadDraftFields()) = LoadReviewAnalyzer.analyze(text, draft, today)

    @Test
    fun `rate per mile outside 0_50 to 12 is flagged`() {
        assertTrue(ReviewFlag.RPM_LOW in review("x", LoadDraftFields(rate = "200", miles = "500")).flags)
        assertTrue(ReviewFlag.RPM_HIGH in review("x", LoadDraftFields(rate = "2600", miles = "200")).flags)
        assertTrue(review("x", LoadDraftFields(rate = "1771.47", miles = "487.37")).flags.isEmpty())
    }

    @Test
    fun `revised confirmation is flagged`() {
        assertTrue(ReviewFlag.REVISED in review("REVISED RATE CONFIRMATION\nTotal: $900").flags)
    }

    @Test
    fun `pickup after delivery and stops out of order are flagged`() {
        val text = """
            Pickup: Dallas, TX 12/05/2026 08:00
            Stop 2: Delivery Tulsa, OK 12/04/2026 10:00
        """.trimIndent()
        val flags = review(text).flags
        assertTrue(ReviewFlag.PICKUP_AFTER_DELIVERY in flags)
        assertTrue(ReviewFlag.STOP_ORDER in flags)
    }

    @Test
    fun `brokers are named from the letterhead or the relay trip layout`() {
        assertEquals("C.H. Robinson", review("C.H. Robinson Contract Addendum and Carrier Load Confirmation").broker)
        val relay = "Trip ID : T-114R1S5MH\n1#: 115DZR7G2\nLoaded - Preloaded\nFri, Nov 27, 10:45 AM EST"
        assertEquals("Amazon Relay", review(relay).broker)
        assertEquals(null, review("Load 123 Dallas to Austin $900").broker)
    }

    @Test
    fun `windows are read from stop blocks, ISO ranges, chat lines and dotted dates`() {
        val chr = """
            RECEIVER #1:     Anyco Clothes        Delivery Date:       7/15/21
            Address:         123 S. 2nd BLVD      *Scheduled Delivery*
                             Denver, CO 80014                          Delivery Time:       11:00-22:00
            SHIPPER #1:      Anyco                Pick Up Date:        7/12/21
        """.trimIndent()
        val w = review(chr)
        assertEquals(LocalDate.of(2021, 7, 15), w.deliveryWindow?.date)
        assertEquals("11:00", w.deliveryWindow?.start)
        assertEquals("22:00", w.deliveryWindow?.end)

        val relay = "Loaded - Preloaded\nFri, Nov 27, 10:45 AM EST\nEmpty - Drop\nFri, Nov 27, 10:09 PM EST"
        assertEquals("22:09", review(relay).deliveryWindow?.start)

        val jb = "   Shipper :1        Pickup\n   SABERT RDC        2022-06-10 13:30 - 2022-06-10 15:30"
        assertEquals("15:30", review(jb).pickupWindow?.end)

        val chat = "Load #45035571 · Baton Rouge, LA → Laredo, TX · Pickup 12/04 09:30 · Deliver 12/05 14:00 · \$3,285"
        assertEquals(LocalDate.of(2026, 12, 5), review(chat).deliveryWindow?.date)

        val ru = "Забор (Pick up): Macon, GA — 05.12.2026 14:00\nДоставка (Drop): Concord, NH — 07.12.2026 15:30"
        assertEquals(LocalDate.of(2026, 12, 7), review(ru).deliveryWindow?.date)
        assertEquals("15:30", review(ru).deliveryWindow?.start)
    }

    @Test
    fun `labelled values are high confidence, values not in the text are low`() {
        val text = "Load # 7C54089\nTotal Rate: \$1,100.00\n284 Miles\nPickup: Sayreville, NJ\nDelivery: Seabrook, NH"
        val draft = LoadDraftFields(
            tripId = "7C54089",
            rate = "1100",
            miles = "300",
            pointA = "Sayreville, NJ",
            pointB = "CHRW Billing",
        )
        val c = review(text, draft).confidence
        assertEquals(FieldConfidence.HIGH, c[LoadField.RATE])
        assertEquals(FieldConfidence.HIGH, c[LoadField.TRIP_ID])
        assertEquals(FieldConfidence.HIGH, c[LoadField.PICKUP])
        assertEquals(FieldConfidence.LOW, c[LoadField.MILES])
        assertEquals(FieldConfidence.LOW, c[LoadField.DELIVERY])
    }

    @Test
    fun `corpus brokers and windows stay above their floors`() {
        var windows = 0
        var windowHits = 0
        var brokers = 0
        var brokerHits = 0
        for (id in CorpusCheck.ids()) {
            val raw = CorpusCheck.sample(id)
            val draft = MessageParseService().extractLoadFields(raw, CorpusCheck.REFERENCE_MILLIS)
            val r = LoadReviewAnalyzer.analyze(raw, draft, today)
            val exp = CorpusCheck.expected(id)
            val broker = exp.optString("broker")
            if (id in CorpusCheck.realIds() && broker.isNotBlank() && !broker.contains("template", true) &&
                !broker.contains("sample", true) && !broker.contains("fixture", true)
            ) {
                brokers++
                if (r.broker != null && broker.contains(r.broker.substringBefore(' '), ignoreCase = true)) brokerHits++
            }
            for ((key, got) in listOf("pickup" to r.pickupWindow, "delivery" to r.deliveryWindow)) {
                val date = exp.optJSONObject(key)?.optString("date")?.takeIf { it.isNotBlank() && it != "null" }
                    ?: continue
                windows++
                if (got?.date?.toString() == date) windowHits++
            }
        }
        println("REVIEW brokers $brokerHits/$brokers windows $windowHits/$windows")
        assertTrue("brokers $brokerHits/$brokers", brokerHits >= brokers * 0.9)
        assertTrue("windows $windowHits/$windows", windowHits >= windows * 0.7)
    }
}
