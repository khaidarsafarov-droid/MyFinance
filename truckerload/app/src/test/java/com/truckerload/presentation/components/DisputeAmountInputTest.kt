package com.truckerload.presentation.components

import com.truckerload.domain.model.Load
import com.truckerload.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DisputeAmountInputTest {

    @Test
    fun blankClears_insteadOfResurrectingOldAmount() {
        assertNull(disputeAmountFrom("", Money.fromDollars(150.0)))
        assertNull(disputeAmountFrom("  ", Money.fromDollars(150.0)))
    }

    @Test
    fun typedAmountWins_garbageKeepsSaved() {
        assertEquals(Money.fromDollars(200.0), disputeAmountFrom("200", Money.fromDollars(150.0)))
        assertEquals(Money.fromDollars(150.0), disputeAmountFrom(".", Money.fromDollars(150.0)))
    }

    @Test
    fun unsavedAmount_isCommittedWhenSectionCloses() {
        val load = sample(amount = null)
        assertEquals(Money.fromDollars(150.0), pendingDisputeAmount("150", load)?.disputeAmount)
        assertNull(pendingDisputeAmount("", load))
        assertNull(pendingDisputeAmount("150", load.copy(isDispute = false)))
    }

    private fun sample(amount: Double?) = Load(
        id = "1",
        tripId = "T-1",
        date = "2026-08-23",
        totalRate = Money.fromDollars(2000.0),
        totalMiles = 100.0,
        pointA = "A",
        pointB = "B",
        puCount = 1,
        delCount = 1,
        weekNumber = 34,
        year = 2026,
        rawMessage = "",
        parsedAt = 1L,
        updatedAt = 1L,
        isDispute = true,
        disputeAmount = amount?.let { Money.fromDollars(it) },
    )
}
