package com.truckerload.utils

import com.truckerload.domain.money.Money
import com.truckerload.domain.money.sum
import com.truckerload.utils.AccountantWorkbookBuilder.blank
import com.truckerload.utils.AccountantWorkbookBuilder.dateCell
import com.truckerload.utils.AccountantWorkbookBuilder.integerCell
import com.truckerload.utils.AccountantWorkbookBuilder.moneyCell
import com.truckerload.utils.AccountantWorkbookBuilder.text

/** Paychecks, other expenses and the tax lines of the Summary sheet. */
internal object AccountantWorkbookTaxSheets {

    fun paychecksSheet(input: AccountantWorkbookBuilder.Input): WorkbookSheet {
        val l = input.labels
        val header = listOf(
            text(l.colWeekEnd),
            text(l.colDeposit),
            text(l.colSettlement),
            text(l.colTaxDate),
            text(l.colGross),
            text(l.colNet),
        )
        val body = input.paychecks
            .sortedWith(compareBy({ it.taxDate }, { it.weekEndDate }))
            .map { p ->
                listOf(
                    dateCell(p.weekEndDate),
                    dateCell(p.depositDate.orEmpty()),
                    dateCell(p.settlementDate.orEmpty()),
                    dateCell(p.taxDate),
                    p.grossCents?.takeIf { it > 0 }?.let { moneyCell(Money(it)) } ?: blank(),
                    moneyCell(Money(p.netCents)),
                )
            }
        val total = listOf(
            text(l.total),
            blank(),
            blank(),
            blank(),
            moneyCell(Money(input.paychecks.sumOf { it.grossCents?.takeIf { g -> g > 0 } ?: 0L })),
            moneyCell(Money(input.paychecks.sumOf { it.netCents })),
        )
        return WorkbookSheet(l.paychecksSheet, listOf(header) + body + listOf(total), headerRow = true)
    }

    /** Every row with its status; the total counts out-of-pocket (status none) rows only. */
    fun miscSheet(input: AccountantWorkbookBuilder.Input): WorkbookSheet {
        val l = input.labels
        val header = listOf(
            text(l.colDate),
            text(l.colCategory),
            text(l.colDescription),
            text(l.colStatus),
            text(l.colAmount),
        )
        val body = input.miscExpenses
            .sortedBy { it.date }
            .map { entry ->
                listOf(
                    dateCell(entry.date),
                    text(l.categoryNames[entry.category.key] ?: entry.category.key),
                    text(entry.description),
                    text(l.statusNames[entry.reimbStatus.key] ?: entry.reimbStatus.key),
                    moneyCell(entry.amount),
                )
            }
        val total = listOf(
            text(l.miscDeductibleTotal),
            blank(),
            blank(),
            blank(),
            moneyCell(input.miscExpenses.filter { it.isOperatingCost }.map { it.amount }.sum()),
        )
        return WorkbookSheet(l.miscSheet, listOf(header) + body + listOf(total), headerRow = true)
    }

    fun summaryTaxRows(input: AccountantWorkbookBuilder.Input): List<List<WorkbookCell>> {
        val l = input.labels
        val rows = mutableListOf<List<WorkbookCell>>()
        if (input.paychecks.isNotEmpty()) {
            rows += listOf(text(l.paycheckCount), integerCell(input.paychecks.size))
            val gross = input.paychecks.sumOf { it.grossCents?.takeIf { g -> g > 0 } ?: 0L }
            rows += listOf(text(l.paycheckGrossTotal), moneyCell(Money(gross)))
        }
        input.estimatedTaxCents?.let { rows += listOf(text(l.estimatedTax), moneyCell(Money(it))) }
        if (input.payments.isNotEmpty()) {
            rows += listOf(blank(), blank())
            rows += listOf(text(l.paymentsHeader), blank())
            rows += listOf(text(l.colQuarter), text(l.colPaidDate), text(l.colAmount), text(l.colConfirmation))
            input.payments.sortedWith(compareBy({ it.quarter }, { it.paidDate })).forEach { p ->
                rows += listOf(
                    text("Q${p.quarter}"),
                    dateCell(p.paidDate),
                    moneyCell(Money(p.amountCents)),
                    text(p.note),
                )
            }
            rows += listOf(text(l.paymentsTotal), blank(), moneyCell(Money(input.payments.sumOf { it.amountCents })))
        }
        input.reconciliationNote?.takeIf { it.isNotBlank() }?.let {
            rows += listOf(blank(), blank())
            rows += listOf(text(l.reconciliation), text(it))
        }
        return rows
    }
}
