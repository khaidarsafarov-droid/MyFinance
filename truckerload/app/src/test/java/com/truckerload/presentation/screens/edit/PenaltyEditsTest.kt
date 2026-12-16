package com.truckerload.presentation.screens.edit

import com.truckerload.domain.model.Penalty
import com.truckerload.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PenaltyEditsTest {
    private val late = Penalty(1, "l1", "Late delivery", Money.fromDollars(150.0))

    @Test
    fun addsPenaltyWithTrimmedReason() {
        val list = PenaltyEdits.add(listOf(late), "l1", "  Lumper  ", "75.50")

        assertEquals(2, list!!.size)
        assertEquals("Lumper", list[1].description)
        assertEquals(Money.fromDollars(75.5), list[1].amount)
        assertEquals("l1", list[1].loadId)
    }

    @Test
    fun rejectsBlankReasonOrNonPositiveAmount() {
        assertNull(PenaltyEdits.add(emptyList(), "l1", " ", "10"))
        assertNull(PenaltyEdits.add(emptyList(), "l1", "Late", "0"))
        assertNull(PenaltyEdits.add(emptyList(), "l1", "Late", "abc"))
    }

    @Test
    fun removesByIndex() {
        assertEquals(emptyList<Penalty>(), PenaltyEdits.remove(listOf(late), 0))
    }
}
