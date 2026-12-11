package com.truckerload.presentation.screens.paycheck

import com.truckerload.domain.model.Paycheck
import com.truckerload.domain.money.Money
import com.truckerload.domain.paycheck.PaycheckDetailFields
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Gemini P0 #1/#2: the pay date is its own field and gross is editable. */
class PaycheckEditorApplyEditTest {

    private val original = Paycheck(
        id = 4,
        weekNumber = 49,
        year = 2026,
        weekLabel = "W49",
        weekStartDate = "2026-11-29",
        weekEndDate = "2026-12-05",
        driverName = null,
        grossAmount = null,
        netAmount = Money.fromDollars(2000.0),
        rawExtractedText = "",
        sourceFileName = null,
        addedAt = 5_000L,
        depositDate = 1_000L,
    )

    private fun state(details: PaycheckDetailFields, depositDate: Long) = PaycheckEditorState(
        paycheck = original,
        netText = "2100",
        details = details,
        depositDate = depositDate,
        sourceFileName = null,
        sourceFilePath = null,
        originalSourceFilePath = null,
    )

    @Test
    fun edit_writesDepositDateAndGross_keepsWeekAndAddedAt() {
        val edited = PaycheckEditorController.applyEdit(
            state(PaycheckDetailFields(gross = "3500", deductions = "400", miles = "2600", company = "Acme"), 7_000L),
            Money.fromDollars(2100.0),
        )
        assertEquals(7_000L, edited.depositDate)
        assertEquals(5_000L, edited.addedAt)
        assertEquals(49, edited.weekNumber)
        assertEquals(Money.fromDollars(3500.0), edited.grossAmount)
        assertEquals(Money.fromDollars(400.0), edited.deductions)
        assertEquals(2600.0, edited.miles!!, 0.0)
        assertEquals("Acme", edited.company)
    }

    @Test
    fun edit_withoutTouchingTheDate_keepsThePayDate() {
        val edited = PaycheckEditorController.applyEdit(state(PaycheckDetailFields(), original.payDateMillis), Money.fromDollars(2100.0))
        assertEquals(1_000L, edited.payDateMillis)
        assertNull(edited.grossAmount)
    }
}
