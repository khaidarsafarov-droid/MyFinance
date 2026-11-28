package com.truckerload.domain.parser

/**
 * Broker header/footer address lines (`Broker: ...`, `Remit to:`, `Bill to:`, `PO Box`, `MC#`, `DOT#`).
 * The broker's own office city must never become a pickup or delivery; this is used only for the
 * last-resort "first and last city" guess, never on labelled stop sections.
 */
internal object BrokerAddressLines {
    /** Line starts that introduce the broker's own address; the address may continue on the next line. */
    private val header = Regex(
        """^\W*(?:broker|billing|bill\s+to|remit(?:\s+(?:to|payment|invoices?))?|send\s+invoices?(?:\s+to)?|""" +
            """invoices?\s+to|corporate\s+office|headquarters)\b[^:\n]{0,40}:""",
        RegexOption.IGNORE_CASE,
    )

    /** Address fragments that are the broker's wherever they sit on a line. */
    private val inline = Regex(
        """\bp\.?\s*o\.?\s*box\s+\d|\b(?:mc|dot)\s*#\s*\d""",
        RegexOption.IGNORE_CASE,
    )

    /** [text] without broker address lines (a header line, the line after it, and PO Box/MC#/DOT# lines). */
    fun strip(text: String): String {
        val lines = text.lines()
        return lines.filterIndexed { idx, line ->
            !header.containsMatchIn(line) && !inline.containsMatchIn(line) &&
                !header.containsMatchIn(lines.getOrNull(idx - 1).orEmpty())
        }.joinToString("\n")
    }

    /** Cities found by [find] outside broker address lines, when that still leaves two; otherwise all of them. */
    fun <T> preferNonBroker(text: String, find: (String) -> List<T>): List<T> {
        val outside = find(strip(text))
        return if (outside.size >= 2) outside else find(text)
    }

    /**
     * [matches] of [text] that do not start on a broker address line. Unlike [strip] the text is left
     * intact, so a match that spans lines keeps its exact extent; callers decide whether to use the result.
     * Only explicitly labelled headers (`Broker:`, `Remit to:`, `Bill to:` and the line after) count here;
     * bare `PO Box`/`MC#` lines are not enough evidence for the share-sheet reader.
     */
    fun outsideBroker(text: String, matches: List<MatchResult>): List<MatchResult> {
        val ranges = brokerLineRanges(text, includeInline = false)
        return matches.filterNot { m -> ranges.any { m.range.first in it } }
    }

    private fun brokerLineRanges(text: String, includeInline: Boolean): List<IntRange> {
        val ranges = mutableListOf<IntRange>()
        var offset = 0
        var previousWasHeader = false
        for (line in text.lines()) {
            val isHeader = header.containsMatchIn(line)
            val inlineHit = includeInline && inline.containsMatchIn(line)
            if (isHeader || inlineHit || previousWasHeader) ranges += offset..(offset + line.length)
            previousWasHeader = isHeader
            offset += line.length + 1
        }
        return ranges
    }
}
