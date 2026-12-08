package com.truckerload.domain.importing

/**
 * RFC 4180-style table reader for fuel-card CSV exports.
 * Quoted commas, escaped quotes, and newlines inside quotes stay in one cell.
 * A semicolon delimiter is used only when the header line has no commas.
 */
object DieselCsvTable {

    private const val UTF16_LE_BOM_0: Int = 0xFF
    private const val UTF16_LE_BOM_1: Int = 0xFE

    fun read(bytes: ByteArray): List<List<String>> {
        val text = if (bytes.isEmpty()) "" else decode(bytes).removePrefix("\uFEFF")
        return if (text.isBlank()) emptyList() else parse(text, delimiter(text))
    }

    internal fun delimiter(text: String): Char {
        var commas = 0
        var semicolons = 0
        var quoted = false
        for (ch in text) {
            if (ch == '"') {
                quoted = !quoted
            } else if (!quoted && (ch == '\n' || ch == '\r')) {
                break
            } else if (!quoted && ch == ',') {
                commas++
            } else if (!quoted && ch == ';') {
                semicolons++
            }
        }
        return if (commas == 0 && semicolons > 0) ';' else ','
    }

    internal fun parse(text: String, delimiter: Char): List<List<String>> = CsvRows(delimiter).parse(text)

    private class CsvRows(private val delimiter: Char) {
        private val rows = mutableListOf<List<String>>()
        private val row = mutableListOf<String>()
        private val cell = StringBuilder()
        private var quoted = false

        fun parse(text: String): List<List<String>> {
            var index = 0
            while (index < text.length) {
                index += accept(text[index], text.getOrNull(index + 1))
            }
            endCell()
            keepRow()
            return rows
        }

        private fun accept(ch: Char, next: Char?): Int = when {
            ch == '"' && quoted && next == '"' -> {
                cell.append('"')
                QUOTE_PAIR
            }

            ch == '"' -> {
                quoted = !quoted
                ONE
            }

            !quoted && ch == delimiter -> {
                endCell()
                ONE
            }

            !quoted && (ch == '\n' || ch == '\r') -> endRecord(ch, next)

            else -> {
                cell.append(ch)
                ONE
            }
        }

        private fun endRecord(ch: Char, next: Char?): Int {
            endCell()
            keepRow()
            return if (ch == '\r' && next == '\n') QUOTE_PAIR else ONE
        }

        private fun endCell() {
            row += cell.toString()
            cell.setLength(0)
        }

        private fun keepRow() {
            if (row.any { it.isNotBlank() }) rows += row.toList()
            row.clear()
        }
    }

    private fun decode(bytes: ByteArray): String {
        val utf16 = bytes.size >= 2 &&
            bytes[0] == UTF16_LE_BOM_0.toByte() &&
            bytes[1] == UTF16_LE_BOM_1.toByte()
        val charset = if (utf16) Charsets.UTF_16LE else Charsets.UTF_8
        return bytes.toString(charset)
    }

    private const val ONE = 1
    private const val QUOTE_PAIR = 2
}
