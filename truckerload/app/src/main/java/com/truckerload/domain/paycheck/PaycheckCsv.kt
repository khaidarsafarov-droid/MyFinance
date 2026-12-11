package com.truckerload.domain.paycheck

import com.truckerload.domain.expense.MiscExpenseFields
import com.truckerload.domain.model.Paycheck
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

/**
 * CSV for an accountant, same layout as iOS: RFC 4180 (quoted when needed, CRLF), one row per
 * paycheck oldest first, then a totals row. Free text is guarded against formula injection.
 */
object PaycheckCsv {

    val COLUMNS = listOf(
        "Pay period start", "Pay period end", "Week", "Deposit date", "Company", "Driver", "Gross",
        "Deductions", "Net", "Miles", "Net per mile", "Settlement date", "File", "Notes",
    )

    const val TOTAL_LABEL = "Total"
    private const val CRLF = "\r\n"

    fun build(entries: List<Paycheck>, zone: ZoneId = ZoneId.systemDefault()): String {
        val sorted = entries.sortedWith(
            compareBy<Paycheck> { it.weekStartDate }.thenBy { it.payDateMillis }.thenBy { it.id },
        )
        val lines = listOf(COLUMNS.map(::cell)) + sorted.map { row(it, zone) } + listOf(totals(sorted))
        return lines.joinToString(separator = CRLF, postfix = CRLF) { it.joinToString(",") }
    }

    private fun row(p: Paycheck, zone: ZoneId): List<String> = listOf(
        p.weekStartDate,
        p.weekEndDate,
        p.weekNumber.toString(),
        Instant.ofEpochMilli(p.payDateMillis).atZone(zone).toLocalDate().toString(),
        cell(p.company.orEmpty()),
        cell(p.driverName.orEmpty()),
        p.grossAmount?.formatPlain().orEmpty(),
        PaycheckMath.deductions(p)?.formatPlain().orEmpty(),
        p.netAmount.formatPlain(),
        p.miles?.let(::miles).orEmpty(),
        PaycheckMath.netPerMile(p)?.let(::perMile).orEmpty(),
        PaycheckDates.settlementIso(p.settlementDate).orEmpty(),
        cell(p.sourceFileName.orEmpty()),
        cell(p.notes.orEmpty()),
    )

    private fun totals(sorted: List<Paycheck>): List<String> {
        val summary = PaycheckSummary.of(sorted)
        val values = mapOf(
            "Pay period start" to TOTAL_LABEL,
            "Gross" to summary.gross?.formatPlain().orEmpty(),
            "Deductions" to summary.deductions?.formatPlain().orEmpty(),
            "Net" to summary.net.formatPlain(),
            "Miles" to summary.miles.takeIf { it > 0.0 }?.let(::miles).orEmpty(),
            "Net per mile" to summary.netPerMile?.let(::perMile).orEmpty(),
        )
        return COLUMNS.map { values[it].orEmpty() }
    }

    private fun miles(value: Double): String = String.format(Locale.US, "%.1f", value)

    private fun perMile(value: Double): String = String.format(Locale.US, "%.2f", value)

    private fun cell(value: String): String = MiscExpenseFields.csvQuote(neutralizeFormula(value))

    /** Spreadsheet formula injection guard for free text. */
    private fun neutralizeFormula(value: String): String {
        val risky = value.isNotEmpty() && value.first() in FORMULA_START
        return if (risky) "'$value" else value
    }

    private val FORMULA_START = setOf('=', '+', '-', '@', '\t', '\r')
}

/** Statement date `yyyy-MM-dd` ↔ epoch ms at 12:00 UTC (same calendar day in every US zone). */
object PaycheckDates {
    fun settlementMillis(iso: String?): Long? {
        val day = iso?.trim()?.take(ISO_LENGTH).orEmpty()
        val date = runCatching { java.time.LocalDate.parse(day) }.getOrNull()
        return date?.atTime(NOON, 0)?.toInstant(ZoneOffset.UTC)?.toEpochMilli()
    }

    fun settlementIso(millis: Long?): String? {
        val instant = millis?.let(Instant::ofEpochMilli) ?: return null
        return instant.atZone(ZoneOffset.UTC).toLocalDate().toString()
    }

    private const val ISO_LENGTH = 10
    private const val NOON = 12
}
