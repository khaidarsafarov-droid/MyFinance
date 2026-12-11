package com.truckerload.presentation.screens.tax

import com.truckerload.domain.finance.FinPaycheck
import com.truckerload.domain.finance.ReimbStatus
import com.truckerload.domain.model.MiscExpense
import com.truckerload.domain.money.Money
import com.truckerload.domain.tax.AccountantExportSection
import com.truckerload.utils.AccountantWorkbookBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** P0: an unchecked section must not leak rows or keep an empty export alive. */
class TaxExportSelectionTest {

    @Test
    fun miscForYear_keepsOnlyThatYear() {
        val expenses = listOf(expense("2026-03-01"), expense("2025-12-31"))
        assertEquals(listOf("2026-03-01"), TaxExportSelection.miscForYear(expenses, 2026).map { it.date })
    }

    @Test
    fun dieselOnly_withMiscElsewhere_isEmpty() {
        val input = input(misc = listOf(expense("2026-04-02")))
        assertTrue(TaxExportSelection.isEmpty(input, setOf(AccountantExportSection.DIESEL)))
    }

    @Test
    fun maintenance_withOnlyMisc_isEmpty() {
        val input = input(misc = listOf(expense("2026-04-02")))
        assertTrue(TaxExportSelection.isEmpty(input, setOf(AccountantExportSection.MAINTENANCE)))
    }

    @Test
    fun otherExpenses_withMisc_isNotEmpty() {
        val input = input(misc = listOf(expense("2026-04-02")))
        assertFalse(TaxExportSelection.isEmpty(input, setOf(AccountantExportSection.OTHER_EXPENSES)))
    }

    @Test
    fun miscForYear_keepsEveryStatus() {
        val expenses = listOf(expense("2026-03-01"), expense("2026-03-02").copy(reimbStatus = ReimbStatus.REIMBURSED))
        assertEquals(2, TaxExportSelection.miscForYear(expenses, 2026).size)
    }

    @Test
    fun paycheckRows_useTaxDateYear() {
        val paychecks = listOf(
            FinPaycheck("a", weekEndDate = "2025-12-27", netCents = 1L, depositDate = "2026-01-02"),
            FinPaycheck("b", weekEndDate = "2026-12-26", netCents = 1L, settlementDate = "2027-01-01"),
            FinPaycheck("c", weekEndDate = "2026-06-06", netCents = 1L),
        )
        assertEquals(listOf("a", "c").size, TaxExportSelection.paycheckRows(paychecks, 2026).size)
        assertEquals("2026-01-02", TaxExportSelection.paycheckRows(paychecks, 2026)[0].taxDate)
    }

    @Test
    fun perDiemEmpty_ignoresMisc() {
        val input = input(misc = listOf(expense("2026-04-02")))
        assertTrue(TaxExportSelection.isEmpty(input, setOf(AccountantExportSection.PER_DIEM)))
    }

    @Test
    fun allSections_withMisc_isNotEmpty() {
        val input = input(misc = listOf(expense("2026-04-02")))
        assertFalse(TaxExportSelection.isEmpty(input, setOf(AccountantExportSection.ALL)))
    }

    @Test
    fun allSections_withNothing_isEmpty() {
        assertTrue(TaxExportSelection.isEmpty(input(), setOf(AccountantExportSection.ALL)))
    }

    private fun input(misc: List<MiscExpense> = emptyList()) = AccountantWorkbookBuilder.Input(
        year = 2026,
        loads = emptyList(),
        diesel = emptyList(),
        perDiemDates = emptySet(),
        maintenance = emptyList(),
        grossIncome = 0.0,
        miscExpenses = misc,
    )

    private fun expense(date: String) = MiscExpense(
        amount = Money.fromDollars(40.0),
        description = "shop",
        date = date,
        createdAt = 1L,
        updatedAt = 1L,
    )
}
