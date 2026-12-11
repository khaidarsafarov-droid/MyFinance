package com.truckerload.domain.expense

import com.truckerload.domain.finance.DateWindow
import com.truckerload.domain.finance.ExpenseCategory
import com.truckerload.domain.finance.ExpenseSummary
import com.truckerload.domain.finance.FinanceMetrics
import com.truckerload.domain.finance.FinancePeriods
import com.truckerload.domain.finance.FinanceRecordMappers
import com.truckerload.domain.finance.PeriodKind
import com.truckerload.domain.finance.ReimbStatus
import com.truckerload.domain.model.MiscExpense
import java.time.DayOfWeek
import java.time.LocalDate

/** Other expenses pills: Week | Month (default) | YTD | All. */
val EXPENSE_PERIODS: List<PeriodKind> = listOf(PeriodKind.WEEK, PeriodKind.MONTH, PeriodKind.YTD, PeriodKind.ALL)

data class ExpenseFilter(
    val kind: PeriodKind = PeriodKind.MONTH,
    /** Stepper offset: 0 = current, -1 = previous (hidden on All). */
    val offset: Int = 0,
    val category: ExpenseCategory? = null,
    val pendingOnly: Boolean = false,
    val query: String = "",
) {
    val isFiltered: Boolean get() = category != null || pendingOnly || query.isNotBlank()
}

data class ExpenseListView(
    val window: DateWindow,
    /** Rows in the period (before category / status / search), for the hero. */
    val periodSummary: ExpenseSummary,
    val rows: List<MiscExpense>,
)

/** Period window, hero totals and the filtered list for the Other expenses screen. */
object ExpenseListFilter {

    fun window(filter: ExpenseFilter, all: List<MiscExpense>, today: LocalDate, weekStartDay: DayOfWeek): DateWindow {
        val dates = all.mapNotNull { com.truckerload.domain.finance.FinanceDates.parseIso(it.date) }
        return FinancePeriods.window(
            kind = filter.kind,
            anchor = today,
            k = if (filter.kind == PeriodKind.ALL) 0 else filter.offset,
            weekStartDay = weekStartDay,
            earliest = dates.minOrNull(),
            latest = dates.maxOrNull(),
        )
    }

    fun view(
        filter: ExpenseFilter,
        all: List<MiscExpense>,
        loadRefs: Map<String, String>,
        today: LocalDate,
        weekStartDay: DayOfWeek,
    ): ExpenseListView {
        val window = window(filter, all, today, weekStartDay)
        val inPeriod = all.filter { it.date in window }
        val summary = FinanceMetrics.expenseSummary(inPeriod.map(FinanceRecordMappers::expense))
        val q = filter.query.trim().lowercase()
        val rows = inPeriod
            .filter { filter.category == null || it.category == filter.category }
            .filter { !filter.pendingOnly || it.reimbStatus == ReimbStatus.PENDING }
            .filter { q.isEmpty() || matches(it, q, loadRefs) }
            .sortedWith(compareByDescending<MiscExpense> { it.date }.thenByDescending { it.createdAt })
        return ExpenseListView(window, summary, rows)
    }

    /** Search covers description, category, load ref and amount. */
    fun matches(expense: MiscExpense, q: String, loadRefs: Map<String, String>): Boolean {
        val amount = expense.amount.cents
        val amountText = "%d.%02d".format(amount / CENTS, amount % CENTS)
        val ref = expense.loadId?.let { loadRefs[it] }.orEmpty()
        return expense.description.lowercase().contains(q) ||
            expense.category.key.contains(q) ||
            ref.lowercase().contains(q) ||
            amountText.contains(q.removePrefix("$").replace(',', '.'))
    }

    private const val CENTS = 100
}
