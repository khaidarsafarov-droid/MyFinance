@file:Suppress(
    "MagicNumber",
    "ReturnCount",
    "MaxLineLength",
    "CyclomaticComplexMethod",
    "NestedBlockDepth",
    "LoopWithTooManyJumpStatements",
)

package com.truckerload.domain.parser

import com.truckerload.domain.import.parser.CsvLoadParser

/**
 * Header-aware draft for CSV / TSV exports the row parser cannot finish: Relay payout exports
 * (`Trip ID … Est. Pay … Total Mi`, a tour row plus load rows whose `Gross Pay` adds up), broker
 * sheets with a `total` next to `linehaul`, and `PU City` + `PU St` column pairs.
 * [explicitTotal] is true when the rate came from a total / gross / payout column.
 */
internal object DelimitedDraftExtractor {
    private const val MIN_COLUMNS = 3

    data class Draft(
        val tripId: String,
        val rate: Double?,
        val explicitTotal: Boolean,
        val miles: Double?,
        val pickup: String,
        val delivery: String,
    )

    private val totalHeader = Regex("""(?i)^(?:total(?:\s*pay)?|gross(?:\s*pay)?|est\.?\s*pay|payout|total\s*payout)$""")
    private val rateHeader = Regex("""(?i)^(?:rate|linehaul|line\s*haul|base\s*rate|amount)$""")
    private val milesHeaders = listOf(Regex("""(?i)^(?:miles|total\s*mi(?:les)?|distance)$"""), Regex("""(?i)^loaded\s*mi(?:les)?$"""))
    private val idHeaders = listOf(Regex("""(?i)^trip\s*_?id$"""), Regex("""(?i)^(?:load|order)\s*(?:_|\s)?(?:#|id|number|no)$"""))
    private val pickupCity = Regex("""(?i)^(?:pu|pickup|origin)\s*city$|^origin$""")
    private val pickupState = Regex("""(?i)^(?:pu|pickup|origin)\s*(?:st|state)$""")
    private val deliveryCity = Regex("""(?i)^(?:del|delivery|dest(?:ination)?)\s*city$|^dest(?:ination)?$""")
    private val deliveryState = Regex("""(?i)^(?:del|delivery|dest(?:ination)?)\s*(?:st|state)$""")

    fun extract(raw: String): Draft? {
        val lines = raw.lineSequence().map { it.trimEnd() }.filter { it.isNotBlank() }.toList()
        if (lines.size < 2) return null
        val delimiter = listOf('\t', ',', ';').firstOrNull { d ->
            val count = split(lines.first(), d).size
            count >= MIN_COLUMNS && lines.drop(1).any { split(it, d).size == count }
        } ?: return null
        val headers = split(lines.first(), delimiter).map { it.trim() }
        val rows = lines.drop(1).map { split(it, delimiter) }.filter { it.size == headers.size }
        val first = rows.firstOrNull() ?: return null
        fun col(regex: Regex) = headers.indexOfFirst { regex.matches(it) }.takeIf { it >= 0 }
        fun cell(row: List<String>, index: Int?) = index?.let { row.getOrNull(it)?.trim() }.orEmpty()
        fun money(value: String) = value.replace(Regex("""[$,\s]|usd"""), "").toDoubleOrNull()

        val idColumn = idHeaders.firstNotNullOfOrNull { col(it) }
        val tripId = cell(first, idColumn)
        val totalColumn = col(totalHeader)
        val tripRows = firstTripRows(rows, idColumn, first) { row, index -> cell(row, index) }
        val total = totalColumn?.let { c ->
            val values = tripRows.mapNotNull { money(cell(it, c)) }
            values.sum().takeIf { values.isNotEmpty() && it > 0.0 }
        }
        val rate = total ?: money(cell(first, col(rateHeader)))
        val miles = milesHeaders.firstNotNullOfOrNull { r -> col(r)?.let { money(cell(first, it)) }?.takeIf { it > 0.0 } }
        return Draft(
            tripId = tripId,
            rate = rate?.takeIf { it > 0.0 },
            explicitTotal = total != null,
            miles = miles,
            pickup = place(cell(first, col(pickupCity)), cell(first, col(pickupState))),
            delivery = place(cell(first, col(deliveryCity)), cell(first, col(deliveryState))),
        ).takeIf { it.tripId.isNotBlank() || it.rate != null }
    }

    private val summaryWords = setOf("total", "subtotal", "grand total", "sum", "totals", "итого", "всего", "сумма")

    private fun isSummaryRow(row: List<String>): Boolean = row.any { cell ->
        cell.trim().trim { !it.isLetterOrDigit() && !it.isWhitespace() }.lowercase() in summaryWords
    }

    /**
     * Lines of the first trip add up (a Relay tour plus its fuel line). A blank-id row belongs to the
     * trip above it, a Total / Итого / Всего row is never added, and an id needs a digit. Without a
     * usable id column only the first row counts.
     */
    private fun firstTripRows(
        rows: List<List<String>>,
        idColumn: Int?,
        first: List<String>,
        cell: (List<String>, Int?) -> String,
    ): List<List<String>> {
        val dataRows = rows.filterNot(::isSummaryRow)
        fun idOf(row: List<String>) = cell(row, idColumn).trim().lowercase().takeIf { it.isNotEmpty() }
        fun hasDigit(id: String?) = id?.any { it.isDigit() } == true
        val firstId = idColumn?.let { dataRows.firstNotNullOfOrNull { row -> idOf(row)?.takeIf(::hasDigit) } }
            ?: return listOf(first)
        var activeId: String? = null
        return dataRows.filter { row ->
            idOf(row)?.let { activeId = it }
            activeId == firstId
        }
    }

    private fun place(city: String, state: String): String = when {
        city.isBlank() -> ""
        state.length == 2 && !city.contains(',') -> "$city, ${state.uppercase()}"
        else -> city
    }

    private fun split(line: String, delimiter: Char): List<String> = when (delimiter) {
        ',' -> CsvLoadParser.splitCsvLine(line)
        else -> line.split(delimiter).map { it.trim().trim('"').trim() }
    }
}
