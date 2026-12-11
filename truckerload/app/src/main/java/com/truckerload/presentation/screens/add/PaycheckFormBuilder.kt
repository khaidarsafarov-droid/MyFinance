package com.truckerload.presentation.screens.add

import com.truckerload.domain.model.Paycheck
import com.truckerload.domain.money.Money
import com.truckerload.domain.paycheck.PaycheckDates

/**
 * Builds the row an add-form save writes. Every field comes from the form: a replaced week
 * keeps only its id, never its old gross, file or text (the stale-replace P0).
 */
internal object PaycheckFormBuilder {

    fun build(
        form: AddPaycheckUiState,
        amount: Double,
        replacedId: Int?,
        copiedPath: String?,
        week: Triple<String, String, String>,
    ): Paycheck {
        val details = form.details
        val hasFile = copiedPath != null
        return Paycheck(
            id = replacedId ?: 0,
            weekNumber = form.weekNumber,
            year = form.year,
            weekLabel = week.third,
            weekStartDate = week.first,
            weekEndDate = week.second,
            driverName = form.driverName,
            grossAmount = details.grossMoney(),
            netAmount = Money.fromDollars(amount),
            rawExtractedText = form.rawExtractedText,
            sourceFileName = form.sourceFileName?.takeIf { hasFile },
            addedAt = form.recordedAtMillis,
            sourceFilePath = copiedPath,
            company = details.companyValue(),
            notes = details.notesValue(),
            depositDate = form.recordedAtMillis,
            deductions = details.deductionsMoney(),
            miles = details.milesValue(),
            settlementDate = PaycheckDates.settlementMillis(form.settlementDate),
        )
    }
}
