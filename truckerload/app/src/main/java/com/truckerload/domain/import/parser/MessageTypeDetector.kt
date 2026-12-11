package com.truckerload.domain.import.parser

import com.truckerload.domain.parser.MessageClassifier

object MessageTypeDetector {

    fun detect(text: String): ImportMessageType {
        val trimmed = text.trim()
        if (trimmed.isBlank()) return ImportMessageType.UNKNOWN

        return when {
            TelegramHtmlExportParser.isTelegramExport(trimmed) -> ImportMessageType.TELEGRAM_HTML
            TelegramJsonExportParser.isTelegramJsonExport(trimmed) -> ImportMessageType.TELEGRAM_JSON
            isCsv(trimmed) -> ImportMessageType.CSV
            isHtml(trimmed) -> ImportMessageType.HTML
            isExportFormat(trimmed) -> ImportMessageType.EXPORT_TEXT
            isRelayFormat(trimmed) -> ImportMessageType.RELAY_TEXT
            MessageClassifier.isLoadLike(trimmed) -> ImportMessageType.RELAY_TEXT
            else -> ImportMessageType.PLAIN_TEXT
        }
    }

    private fun isHtml(text: String): Boolean =
        text.contains("<html", ignoreCase = true) ||
            text.contains("<!DOCTYPE", ignoreCase = true)

    private fun isRelayFormat(text: String): Boolean {
        val relayMarkers = listOf(
            "Trip ID:", "Total Rate:", "Total Loaded Miles:",
            "PU#", "Del-", "Amazon Relay",
        )
        return relayMarkers.count { text.contains(it, ignoreCase = true) } >= 2
    }

    private fun isCsv(text: String): Boolean {
        val lines = text.removePrefix("\uFEFF").lineSequence().filter { it.isNotBlank() }.take(2).toList()
        val firstLine = lines.firstOrNull()?.trim()?.trim('\uFEFF').orEmpty()
        val delimiter = CsvLoadParser.delimiterOf(firstLine)
        if (!firstLine.contains(delimiter)) return false
        val cols = CsvLoadParser.splitCsvLine(firstLine, delimiter).map { it.trim().lowercase() }
        val hasTrip = cols.any { CsvLoadParser.headerHasToken(it, setOf("trip", "tripid")) }
        val hasRate = cols.any { CsvLoadParser.headerHasToken(it, setOf("rate")) }
        val hasDate = cols.any { CsvLoadParser.headerHasToken(it, setOf("date")) }
        // A short dated header only counts with a data row, so one sentence with a comma is not a CSV.
        val shortDated = hasDate && cols.size >= MIN_DATED_COLUMNS && lines.size >= 2
        return hasTrip && hasRate && (cols.size >= MIN_HEADER_COLUMNS || shortDated)
    }

    private fun isExportFormat(text: String): Boolean {
        val exportLine = Regex(
            """\d{2}\.\d{2}\.\d{4}\s*\|.+→.+\|.+mi\s*\|""",
            RegexOption.IGNORE_CASE,
        )
        return exportLine.containsMatchIn(text)
    }

    private const val MIN_HEADER_COLUMNS = 4
    private const val MIN_DATED_COLUMNS = 3
}
