package com.truckerload.presentation.screens.tax

import com.truckerload.domain.model.MiscExpense
import com.truckerload.domain.tax.AccountantExportSection
import com.truckerload.utils.AccountantWorkbookBuilder

/**
 * Which rows belong in the accountant workbook for the sections the driver checked.
 * Misc expenses travel with maintenance. An unchecked section must not keep the file
 * from counting as empty, and must not be written into the workbook.
 */
internal object TaxExportSelection {

    fun miscForYear(expenses: List<MiscExpense>, year: Int): List<MiscExpense> {
        val prefix = "%04d-".format(year)
        return expenses.filter { expense -> expense.date.startsWith(prefix) }
    }

    fun isEmpty(input: AccountantWorkbookBuilder.Input, sections: Set<AccountantExportSection>): Boolean {
        val resolved = AccountantWorkbookBuilder.resolveSections(sections)
        return resolved.all { section ->
            when (section) {
                AccountantExportSection.LOADS -> input.loads.isEmpty()

                AccountantExportSection.DIESEL -> input.diesel.isEmpty()

                AccountantExportSection.PER_DIEM -> input.perDiemDates.isEmpty()

                AccountantExportSection.MAINTENANCE ->
                    input.maintenance.isEmpty() && input.miscExpenses.isEmpty()

                AccountantExportSection.ALL -> true
            }
        }
    }
}
