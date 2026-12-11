package com.truckerload.domain.paycheck

import com.truckerload.domain.expense.MiscExpenseFields
import com.truckerload.domain.model.Paycheck
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

/** CSV for an accountant: one row per paycheck of the selected period, oldest first. */
object PaycheckCsv {

    const val HEADER =
        "week_start,week_end,pay_date,company,driver,gross_usd,deductions_usd,net_usd,miles," +
            "net_per_mile,settlement_date,notes,file"

    fun build(entries: List<Paycheck>, periodLabel: String, zone: ZoneId = ZoneId.systemDefault()): String {
        val sorted = entries.sortedWith(
            compareBy<Paycheck> { it.weekStartDate }.thenBy { it.payDateMillis }.thenBy { it.id },
        )
        val summary = PaycheckSummary.of(sorted)
        return buildString {
            appendLine("# Paychecks,${quote(periodLabel)}")
            appendLine("# count,${summary.count}")
            appendLine("# net_usd,${summary.net.formatPlain()}")
            summary.gross?.let { appendLine("# gross_usd,${it.formatPlain()}") }
            summary.deductions?.let { appendLine("# deductions_usd,${it.formatPlain()}") }
            appendLine(HEADER)
            sorted.forEach { appendLine(row(it, zone)) }
        }
    }

    private fun row(p: Paycheck, zone: ZoneId): String = listOf(
        p.weekStartDate,
        p.weekEndDate,
        Instant.ofEpochMilli(p.payDateMillis).atZone(zone).toLocalDate().toString(),
        quote(p.company.orEmpty()),
        quote(p.driverName.orEmpty()),
        p.grossAmount?.formatPlain().orEmpty(),
        p.deductions?.formatPlain().orEmpty(),
        p.netAmount.formatPlain(),
        p.miles?.let { String.format(Locale.US, "%.1f", it) }.orEmpty(),
        PaycheckMath.netPerMile(p)?.let { String.format(Locale.US, "%.2f", it) }.orEmpty(),
        p.settlementDate?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString() }.orEmpty(),
        quote(p.notes.orEmpty()),
        quote(p.sourceFileName.orEmpty()),
    ).joinToString(",")

    private fun quote(value: String): String = MiscExpenseFields.csvQuote(neutralizeFormula(value))

    /** Spreadsheet formula injection guard for free text. */
    private fun neutralizeFormula(value: String): String =
        if (value.isNotEmpty() && value.first() in FORMULA_START) "'$value" else value

    private val FORMULA_START = setOf('=', '+', '-', '@')
}

/** Statement date `yyyy-MM-dd` ↔ epoch ms at 12:00 UTC (same calendar day in every US zone). */
object PaycheckDates {
    fun settlementMillis(iso: String?): Long? {
        val day = iso?.trim()?.take(ISO_LENGTH) ?: return null
        val date = runCatching { java.time.LocalDate.parse(day) }.getOrNull() ?: return null
        return date.atTime(NOON, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    }

    fun settlementIso(millis: Long?): String? =
        millis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString() }

    private const val ISO_LENGTH = 10
    private const val NOON = 12
}
