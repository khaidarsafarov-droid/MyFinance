package com.truckerload.domain.expense

import com.truckerload.domain.finance.ExpenseCategory
import com.truckerload.domain.finance.ExpenseCsv
import com.truckerload.domain.finance.ReimbStatus
import com.truckerload.domain.model.MiscExpense
import com.truckerload.domain.money.Money
import com.truckerload.utils.MiscExpenseExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MiscExpenseFieldsTest {

    @Test
    fun parseAmount_acceptsCommaAndDollar() {
        assertEquals(25.5, MiscExpenseFields.parseAmount("25,50")!!, 0.001)
        assertEquals(1200.0, MiscExpenseFields.parseAmount("1,200")!!, 0.001)
        assertEquals(1200.0, MiscExpenseFields.parseAmount("$1,200")!!, 0.001)
        assertEquals(80.0, MiscExpenseFields.parseAmount("$ 80")!!, 0.001)
        assertNull(MiscExpenseFields.parseAmount("0"))
        assertNull(MiscExpenseFields.parseAmount("abc"))
    }

    @Test
    fun validate_requiresAmountDescriptionAndDate() {
        assertEquals(
            MiscExpenseFields.Error.AMOUNT,
            MiscExpenseFields.validate("", "Parking", "2026-08-01"),
        )
        assertEquals(
            MiscExpenseFields.Error.DESCRIPTION,
            MiscExpenseFields.validate("10", "  ", "2026-08-01"),
        )
        assertEquals(
            MiscExpenseFields.Error.DATE,
            MiscExpenseFields.validate("10", "Parking", "01.08.2026"),
        )
        assertNull(MiscExpenseFields.validate("10.00", "Parking", "2026-08-01"))
    }

    @Test
    fun csvQuote_escapesCommasAndQuotes() {
        assertEquals("Parking", MiscExpenseFields.csvQuote("Parking"))
        assertEquals("\"Parking, NYC\"", MiscExpenseFields.csvQuote("Parking, NYC"))
        assertEquals("\"He said \"\"ok\"\"\"", MiscExpenseFields.csvQuote("He said \"ok\""))
    }
}

class MiscExpenseExporterTest {

    @Test
    fun csvRows_useLoadRefAndReceiptName() {
        val rows = MiscExpenseExporter.csvRows(
            listOf(
                expense(id = 2, date = "2026-08-03", description = "Scales, NJ", amount = 20.0)
                    .copy(category = ExpenseCategory.SCALES, loadId = "L9", receiptFileName = "r.jpg"),
                expense(id = 1, date = "2026-08-01", description = "Parking", amount = 12.5),
            ),
            mapOf("L9" to "T900"),
        )
        val text = ExpenseCsv.text(rows)
        assertTrue(text.startsWith(ExpenseCsv.HEADER + "\r\n"))
        assertEquals(
            listOf(
                "2026-08-01,other,Parking,12.50,none,,no,",
                "2026-08-03,scales,\"Scales, NJ\",20.00,none,T900,yes,r.jpg",
            ),
            text.split("\r\n").drop(1).filter { it.isNotEmpty() },
        )
    }

    @Test
    fun receiptEntryNames_countPerName() {
        val names = MiscExpenseExporter.receiptEntryNames(
            listOf(
                expense(id = 1, date = "2026-08-01", description = "a", amount = 10.0).copy(receiptFileName = "a.jpg"),
                expense(id = 2, date = "2026-08-01", description = "b", amount = 10.0).copy(receiptFileName = "b.jpg", createdAt = 2L),
                expense(id = 3, date = "2026-08-02", description = "c", amount = 5.0),
            ),
        )
        assertEquals(
            mapOf(1 to "receipts/2026-08-01_other_1000_1.jpg", 2 to "receipts/2026-08-01_other_1000_2.jpg"),
            names,
        )
    }

    @Test
    fun listFilter_searchAndPending() {
        val all = listOf(
            expense(id = 1, date = "2026-08-01", description = "Lumper door 4", amount = 175.0)
                .copy(category = ExpenseCategory.LUMPER, reimbStatus = ReimbStatus.PENDING, loadId = "L1"),
            expense(id = 2, date = "2026-08-02", description = "Parking", amount = 12.5),
        )
        val today = java.time.LocalDate.parse("2026-08-10")
        val base = ExpenseFilter(kind = com.truckerload.domain.finance.PeriodKind.MONTH)
        val month = ExpenseListFilter.view(base, all, mapOf("L1" to "T5002"), today, java.time.DayOfWeek.SUNDAY)
        assertEquals(listOf(2, 1), month.rows.map { it.id })
        assertEquals(1_250L, month.periodSummary.myCostCents)
        assertEquals(17_500L, month.periodSummary.pendingCents)
        val pending = ExpenseListFilter.view(base.copy(pendingOnly = true), all, emptyMap(), today, java.time.DayOfWeek.SUNDAY)
        assertEquals(listOf(1), pending.rows.map { it.id })
        val byRef = ExpenseListFilter.view(base.copy(query = "t5002"), all, mapOf("L1" to "T5002"), today, java.time.DayOfWeek.SUNDAY)
        assertEquals(listOf(1), byRef.rows.map { it.id })
        val byAmount = ExpenseListFilter.view(base.copy(query = "12,50"), all, emptyMap(), today, java.time.DayOfWeek.SUNDAY)
        assertEquals(listOf(2), byAmount.rows.map { it.id })
    }

    @Test
    fun validate_descriptionOptionalOutsideOther() {
        assertNull(MiscExpenseFields.validate("5", "", "2026-08-01", ExpenseCategory.TOLLS))
        assertEquals(MiscExpenseFields.Error.CATEGORY, MiscExpenseFields.validate("5", "x", "2026-08-01", null))
    }

    private fun expense(id: Int, date: String, description: String, amount: Double) = MiscExpense(
        id = id,
        amount = Money.fromDollars(amount),
        description = description,
        date = date,
        createdAt = 1L,
        updatedAt = 1L,
    )
}
