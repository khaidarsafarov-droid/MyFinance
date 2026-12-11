package com.truckerload.presentation.screens.tax

import android.content.Context
import com.truckerload.R
import com.truckerload.domain.finance.FinPaycheck
import com.truckerload.domain.model.MiscExpense
import com.truckerload.domain.tax.AccountantExportSection
import com.truckerload.domain.tax.YearShifts
import com.truckerload.utils.AccountantWorkbookBuilder

/**
 * Which rows belong in the accountant workbook for the sections the driver checked.
 * An unchecked section must not keep the file from counting as empty, and must not be
 * written into the workbook.
 */
internal object TaxExportSelection {

    /** Every misc expense of [year], any status; the workbook totals count status none only. */
    fun miscForYear(expenses: List<MiscExpense>, year: Int): List<MiscExpense> {
        val prefix = "%04d-".format(year)
        return expenses.filter { expense -> expense.date.startsWith(prefix) }
    }

    /** Paychecks whose tax date (deposit ?: settlement ?: week end) falls in [year]. */
    fun paycheckRows(paychecks: List<FinPaycheck>, year: Int): List<AccountantWorkbookBuilder.PaycheckRow> {
        val prefix = "%04d-".format(year)
        return paychecks.filter { it.taxDate.startsWith(prefix) }.map {
            AccountantWorkbookBuilder.PaycheckRow(
                weekEndDate = it.weekEndDate,
                depositDate = it.depositDate,
                settlementDate = it.settlementDate,
                taxDate = it.taxDate,
                grossCents = it.grossCents,
                netCents = it.netCents,
            )
        }
    }

    /** "Cash basis · 1 paycheck ($1,200.00) shifted into 2026 vs Salary", or null when nothing moved. */
    fun reconciliationNote(context: Context, shifts: YearShifts, year: Int): String? {
        if (shifts.isEmpty) return null
        val parts = buildList {
            if (shifts.movedOutCount > 0) {
                add(context.getString(R.string.tax_shift_out, shifts.movedOutCount, money(shifts.movedOutCents), year))
            }
            if (shifts.movedInCount > 0) {
                add(context.getString(R.string.tax_shift_in, shifts.movedInCount, money(shifts.movedInCents), year))
            }
        }
        return parts.joinToString("\n")
    }

    fun isEmpty(input: AccountantWorkbookBuilder.Input, sections: Set<AccountantExportSection>): Boolean {
        val resolved = AccountantWorkbookBuilder.resolveSections(sections)
        return resolved.all { section ->
            when (section) {
                AccountantExportSection.LOADS -> input.loads.isEmpty()
                AccountantExportSection.DIESEL -> input.diesel.isEmpty()
                AccountantExportSection.PER_DIEM -> input.perDiemDates.isEmpty()
                AccountantExportSection.MAINTENANCE -> input.maintenance.isEmpty()
                AccountantExportSection.OTHER_EXPENSES -> input.miscExpenses.isEmpty()
                AccountantExportSection.ALL -> true
            }
        }
    }
}
