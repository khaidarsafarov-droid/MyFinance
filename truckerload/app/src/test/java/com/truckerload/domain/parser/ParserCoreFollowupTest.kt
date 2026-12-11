package com.truckerload.domain.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Follow-ups from the parser core review: dates, signs and cross-checks. */
class ParserCoreFollowupTest {

    @Test
    fun militaryTimeIsNotAYear() {
        val today = LocalDate.of(2026, 11, 20)
        assertEquals(LocalDate.of(2026, 11, 27), MultilingualDate.extract("Pickup Nov 27 0800", today))
        assertEquals(LocalDate.of(2026, 12, 23), MultilingualDate.extract("Delivery Dec 23 1430", today))
    }

    @Test
    fun dayMonthAcceptsACommaBeforeTheYear() {
        val today = LocalDate.of(2026, 11, 20)
        assertEquals(LocalDate.of(2025, 12, 23), MultilingualDate.extract("23 Dec, 2025", today))
    }

    @Test
    fun normalizeDateSkipsAnInvalidFirstDate() {
        assertEquals("2026-03-01", ParseUtils.normalizeDate("Ref 02/30/2026 Date: 03/01/2026"))
    }

    @Test
    fun yearlessLeapDayResolvesToALeapYear() {
        assertEquals("2028-02-29", ParseUtils.normalizeDate("02/29", 2027))
    }

    @Test
    fun negativeZeroIsPlainZero() {
        val parsed = DecimalInput.parseDetailed("-0.00", NumberKind.MONEY)!!
        assertEquals(0.0, parsed.value, 0.0)
        assertTrue(1.0 / parsed.value > 0)
    }

    @Test
    fun negativeDiscountAndDeductionsAreSubtractedOnce() {
        assertEquals(0.96, AmountCrossCheck.sumConfidence(1000.0, 50.0, -649.75, 400.25), 0.0)
        assertEquals(0.96, AmountCrossCheck.sumConfidence(1000.0, 50.0, 649.75, 400.25), 0.0)
        assertEquals(0.97, AmountCrossCheck.netConfidence(3000.0, -500.0, 2500.0), 0.0)
        assertEquals(0.97, AmountCrossCheck.netConfidence(3000.0, 500.0, 2500.0), 0.0)
    }
}
