package com.truckerload.domain.expense

import com.truckerload.domain.finance.ExpenseCategory
import com.truckerload.domain.parser.DecimalInput

/** Validation helpers for Other (road) expenses. */
object MiscExpenseFields {

    enum class Error {
        AMOUNT,
        DESCRIPTION,
        DATE,
        CATEGORY,
    }

    /** Max amount: $999,999.99. */
    const val MAX_AMOUNT_CENTS = 99_999_999L
    private const val CENTS = 100.0

    /** Amount > 0 and <= 999,999.99; `.` or `,` as the decimal mark. */
    @Suppress("ReturnCount")
    fun parseAmount(raw: String): Double? {
        val normalized = raw.trim().removePrefix("$").let { text ->
            if (text.count { it == ',' } == 1 && !text.contains('.')) text.replace(',', '.') else text
        }
        val value = DecimalInput.parse(normalized) ?: return null
        if (value <= 0.0) return null
        if (Math.round(value * CENTS) > MAX_AMOUNT_CENTS) return null
        return value
    }

    /** Description is required only for [ExpenseCategory.OTHER]. */
    @Suppress("ReturnCount", "MaxLineLength")
    fun validate(amountText: String, description: String, dateIso: String, category: ExpenseCategory? = ExpenseCategory.OTHER): Error? {
        if (parseAmount(amountText) == null) return Error.AMOUNT
        if (category == null) return Error.CATEGORY
        if (category == ExpenseCategory.OTHER && description.trim().isEmpty()) return Error.DESCRIPTION
        if (!DATE_ISO.matches(dateIso.trim())) return Error.DATE
        return null
    }

    fun csvQuote(value: String): String {
        val needsQuote = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        if (!needsQuote) return value
        return "\"${value.replace("\"", "\"\"")}\""
    }

    private val DATE_ISO = Regex("""^\d{4}-\d{2}-\d{2}$""")
}
