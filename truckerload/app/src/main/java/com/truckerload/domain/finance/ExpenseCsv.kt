package com.truckerload.domain.finance

import java.time.LocalDate

/** One CSV row input for [ExpenseCsv]. */
data class ExpenseCsvRow(
    val date: String,
    val createdAtMs: Long,
    val category: ExpenseCategory,
    val description: String,
    val amountCents: Long,
    val reimbStatus: ReimbStatus,
    val loadRef: String?,
    val receiptFileName: String?,
)

/** Premium Other-expenses CSV: UTF-8 BOM, CRLF, RFC 4180 quoting, date then createdAt order. */
object ExpenseCsv {
    const val HEADER = "date,category,description,amount_usd," +
        "reimbursement_status,load_ref,receipt_attached,receipt_file"
    val BOM: ByteArray = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
    private const val CRLF = "\r\n"
    private const val CENTS = 100

    fun text(rows: List<ExpenseCsvRow>): String {
        val sorted = rows.sortedWith(compareBy<ExpenseCsvRow> { it.date }.thenBy { it.createdAtMs })
        val lines = listOf(HEADER) + sorted.map { r ->
            listOf(
                r.date,
                r.category.key,
                quote(r.description),
                amount(r.amountCents),
                r.reimbStatus.key,
                quote(r.loadRef.orEmpty()),
                if (r.receiptFileName.isNullOrBlank()) "no" else "yes",
                quote(r.receiptFileName.orEmpty()),
            ).joinToString(",")
        }
        return lines.joinToString(CRLF) + CRLF
    }

    fun bytes(rows: List<ExpenseCsvRow>): ByteArray = BOM + text(rows).toByteArray(Charsets.UTF_8)

    fun amount(cents: Long): String {
        val sign = if (cents < 0) "-" else ""
        val a = kotlin.math.abs(cents)
        return "%s%d.%02d".format(sign, a / CENTS, a % CENTS)
    }

    private val QUOTE_CHARS = setOf(',', '"', '\r', '\n')

    fun quote(v: String): String = if (v.any { it in QUOTE_CHARS }) "\"" + v.replace("\"", "\"\"") + "\"" else v

    /** File token: month `2026-12`, week `start_end`, YTD `2026-YTD` (past year `2025`), all `all`. */
    fun periodToken(kind: PeriodKind, window: DateWindow, today: LocalDate): String = when (kind) {
        PeriodKind.MONTH -> "%04d-%02d".format(window.start.year, window.start.monthValue)
        PeriodKind.WEEK -> "${window.startIso}_${window.endIso}"
        PeriodKind.YTD -> if (window.start.year == today.year) "${window.start.year}-YTD" else "${window.start.year}"
        PeriodKind.ALL -> "all"
        PeriodKind.TWELVE_WEEKS, PeriodKind.QUARTER -> "${window.startIso}_${window.endIso}"
    }

    fun fileName(kind: PeriodKind, window: DateWindow, today: LocalDate): String =
        "TruckoRig_OtherExpenses_${periodToken(kind, window, today)}_${today.toString().replace("-", "")}.csv"
}
