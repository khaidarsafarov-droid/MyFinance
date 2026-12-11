@file:Suppress(
    "ktlint",
    "MagicNumber",
    "ReturnCount",
    "MaxLineLength",
    "CyclomaticComplexMethod",
    "LoopWithTooManyJumpStatements",
)

package com.truckerload.domain.parser

/**
 * Pulls money tokens out of a document without treating ZIP codes, years, dates,
 * weights, or ids as dollars. A bare number counts only when a currency sign or
 * a pay label sits on the same line.
 */
object MoneyScan {

    private val currencyAmount = Regex(
        """(?<![A-Za-z0-9])(?:\(\s*(?:USD|CAD|EUR|CA\$|C\$|\$|€)\s*\d[\d,\s]*(?:[.,]\d{1,4})?\s*\)|-?\s*(?:USD|CAD|EUR|CA\$|C\$|\$|€)\s*-?\d[\d,\s]*(?:[.,]\d{1,4})?-?|\d[\d,\s]*(?:[.,]\d{1,4})?-?\s*(?:USD|CAD|EUR))(?![A-Za-z0-9])""",
        RegexOption.IGNORE_CASE,
    )
    private val labeledAmount = Regex(
        """(?i)\b(?:total|rate|pay|amount|net|gross|line\s*-?\s*haul|price|ppg|ppu)\b[^0-9\n(-]{0,24}(\(\s*\d[\d,]*(?:[.,]\d{1,4})?\s*\)|-?\d[\d,]*(?:[.,]\d{1,4})?-?)""",
    )
    private val dateLike = Regex("""\d{1,4}[./-]\d{1,2}[./-]\d{1,4}""")
    private val weightOrId = Regex(
        """(?i)\b(?:lbs?|pounds?|kg|kgs|oz|gal(?:lons)?|miles?|mi|km|zip|id|po|bol|mc|dot)\b""",
    )

    fun amounts(text: String, kind: NumberKind = NumberKind.MONEY): List<ParsedNumber> {
        if (text.isEmpty()) return emptyList()
        val found = mutableListOf<ParsedNumber>()
        val taken = mutableListOf<IntRange>()
        for (match in currencyAmount.findAll(text)) {
            val line = lineOf(text, match.range.first)
            if (dateLike.containsMatchIn(line) && !line.contains('$') && !line.contains('€')) continue
            val parsed = DecimalInput.parseDetailed(match.value, kind) ?: continue
            found += parsed
            taken += match.range
        }
        for (match in labeledAmount.findAll(text)) {
            if (taken.any { rangesOverlap(it, match.range) }) continue
            val line = lineOf(text, match.range.first)
            val token = match.groupValues[1]
            val tokenStart = match.range.last - token.length + 1
            val tokenInLine = tokenStart - (text.lastIndexOf('\n', match.range.first - 1).let { if (it < 0) 0 else it + 1 })
            val tokenRange = tokenInLine until tokenInLine + token.length
            if (overlapsToken(dateLike, line, tokenRange)) continue
            if (overlapsToken(weightOrId, line, tokenRange)) continue
            val parsed = DecimalInput.parseDetailed(token, kind) ?: continue
            found += parsed
            taken += match.range
        }
        return found
    }

    private fun rangesOverlap(a: IntRange, b: IntRange): Boolean = a.first <= b.last && b.first <= a.last

    /** A date or a unit that touches the amount, including one separating space. */
    private fun overlapsToken(pattern: Regex, line: String, token: IntRange): Boolean =
        pattern.findAll(line).any { match ->
            match.range.first <= token.last + 2 && match.range.last >= token.first - 2
        }

    /** True when [token] is a 4-digit year or a 5-digit ZIP with no decimal. */
    fun looksLikeYearOrZip(token: String): Boolean {
        val digits = token.filter { it.isDigit() }
        if (token.any { it == '.' || it == ',' }) return false
        if (digits.length == 5) return true
        if (digits.length == 4 && (digits.startsWith("19") || digits.startsWith("20"))) return true
        return false
    }

    private fun lineOf(text: String, index: Int): String {
        val start = text.lastIndexOf('\n', index - 1).let { if (it < 0) 0 else it + 1 }
        val end = text.indexOf('\n', index).let { if (it < 0) text.length else it }
        return text.substring(start, end)
    }
}
