package com.truckerload.presentation.components

import com.truckerload.domain.model.Load
import com.truckerload.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class DisputeDateFormatTest {
    @Test
    fun blankStaysEmpty() {
        assertEquals("", formatDisputeDate("", Locale.US))
    }

    @Test
    fun invalidIsoIsReturnedUnchanged() {
        assertEquals("not-a-date", formatDisputeDate("not-a-date", Locale.US))
    }

    @Test
    fun isoDateIsLocalized() {
        val us = formatDisputeDate("2026-11-29", Locale.US)
        assertTrue(us.contains("Nov") || us.contains("11"))
        assertTrue(us.contains("29"))
        val ru = formatDisputeDate("2026-11-29", Locale.forLanguageTag("ru"))
        assertTrue(ru.contains("29"))
    }

    @Test
    fun isoPrefixIsAccepted() {
        val us = formatDisputeDate("2026-01-05T00:00:00Z", Locale.US)
        assertTrue(us.contains("5") || us.contains("05"))
        assertTrue(us.contains("Jan") || us.contains("1"))
    }
}

class ClearedDisputeTest {
    @Test
    fun clearsDateAmountAndFlags() {
        val load = Load(
            id = "l1",
            tripId = "t1",
            date = "2026-11-01",
            totalRate = Money.fromDollars(1000.0),
            totalMiles = 100.0,
            pointA = "A",
            pointB = "B",
            puCount = 1,
            delCount = 1,
            weekNumber = 45,
            year = 2026,
            rawMessage = "raw",
            parsedAt = 0L,
            updatedAt = 0L,
            isDispute = true,
            disputeResponseDate = "2026-11-29",
            disputeCompleted = false,
            disputeAmount = Money.fromDollars(50.0),
            disputeApplyToLoad = true,
        )
        val cleared = clearedDispute(load)
        assertEquals(false, cleared.isDispute)
        assertEquals(null, cleared.disputeResponseDate)
        assertEquals(false, cleared.disputeCompleted)
        assertEquals(null, cleared.disputeAmount)
        assertEquals(false, cleared.disputeApplyToLoad)
        assertEquals(false, cleared.disputeAmountApplied)
        assertEquals(load.totalRate, cleared.totalRate)
    }
}
