package com.truckerload.domain.paycheck

import com.truckerload.domain.model.Paycheck
import com.truckerload.domain.model.PaycheckParseResult
import com.truckerload.domain.money.Money
import com.truckerload.domain.parser.DecimalInput
import com.truckerload.domain.parser.NumberKind

/**
 * Optional statement fields typed (or prefilled from a parsed statement) in the add and edit forms.
 * Blank = not on the statement. A non-blank value that does not parse blocks the save.
 */
data class PaycheckDetailFields(
    val gross: String = "",
    val deductions: String = "",
    val miles: String = "",
    val company: String = "",
    val notes: String = "",
) {
    enum class Field { GROSS, DEDUCTIONS, MILES }

    fun grossMoney(): Money? = money(gross)

    fun deductionsMoney(): Money? = money(deductions)

    fun milesValue(): Double? =
        miles.takeIf { it.isNotBlank() }?.let { DecimalInput.parse(it, NumberKind.MILES) }?.takeIf { it > 0.0 }

    fun companyValue(): String? = company.trim().takeIf { it.isNotEmpty() }

    fun notesValue(): String? = notes.trim().takeIf { it.isNotEmpty() }

    /** First field whose text is not a valid non-negative number. */
    fun invalidField(): Field? = when {
        gross.isNotBlank() && money(gross) == null -> Field.GROSS
        deductions.isNotBlank() && money(deductions) == null -> Field.DEDUCTIONS
        miles.isNotBlank() && milesValue() == null -> Field.MILES
        else -> null
    }

    fun signature(): String = listOf(gross, deductions, miles, company, notes).joinToString("\u001f")

    companion object {
        fun from(paycheck: Paycheck): PaycheckDetailFields = PaycheckDetailFields(
            gross = paycheck.grossAmount?.let(PaycheckSalaryFields::formatAmount).orEmpty(),
            deductions = paycheck.deductions?.let(PaycheckSalaryFields::formatAmount).orEmpty(),
            miles = paycheck.miles?.let(::formatMiles).orEmpty(),
            company = paycheck.company.orEmpty(),
            notes = paycheck.notes.orEmpty(),
        )

        /** A parsed statement fills every field it found; [current] keeps notes (never on a statement). */
        fun fromParse(result: PaycheckParseResult, current: PaycheckDetailFields): PaycheckDetailFields =
            PaycheckDetailFields(
                gross = result.grossAmount?.let(PaycheckSalaryFields::formatAmount).orEmpty(),
                deductions = result.deductionsAmount?.let(PaycheckSalaryFields::formatAmount).orEmpty(),
                miles = result.miles?.let(::formatMiles).orEmpty(),
                company = result.company ?: current.company,
                notes = current.notes,
            )

        fun formatMiles(miles: Double): String =
            if (miles % 1.0 == 0.0) miles.toLong().toString() else "%.1f".format(java.util.Locale.US, miles)

        private fun money(raw: String): Money? {
            if (raw.isBlank()) return null
            val value = DecimalInput.parse(raw) ?: return null
            return if (value < 0.0) null else Money.fromDollars(value)
        }
    }
}
