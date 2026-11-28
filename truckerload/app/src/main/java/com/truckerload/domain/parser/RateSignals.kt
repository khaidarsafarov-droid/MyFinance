@file:Suppress(
    "MagicNumber",
    "ReturnCount",
    "MaxLineLength",
    "CyclomaticComplexMethod",
    "NestedBlockDepth",
    "LoopWithTooManyJumpStatements",
)

package com.truckerload.domain.parser

/**
 * Rate lines that leave no doubt, read before any heuristic:
 * a revised rate (`NEW RATE: $1,495.00`) beats the previous one, an explicit total
 * (`Total USD $1,210.00`, `Total pay $1,435.00 (Rate includes tarp fee)`) beats a line item such as
 * `Flat Rate $900.00`, and a currency-labelled rate (`Rate: CAD $1485.00`) beats a bare number.
 */
internal object RateSignals {
    private const val MIN_RATE = 100.0
    private const val MAX_RATE = 50_000.0
    private const val AMOUNT = """(?:usd|cad|us\$)?\s*\$?\s*(\d{1,3}(?:,\d{3})+(?:\.\d{1,2})?|\d+(?:\.\d{1,2})?)"""

    private val revised = Regex(
        """(?im)^[\t *>-]*(?:new|revised|updated|corrected|final)\s+(?:total\s+|carrier\s+)?(?:rate|pay)\b[\t :=\-]*$AMOUNT""",
    )
    private val total = Regex(
        """(?im)^[\t *>-]*total(?:[\t ]+(?:pay(?:out)?|rate|amount|carrier[\t ]+pay|due|charges?))?[\t :=\-]*""" +
            """(?:usd|cad)?[\t ]*\$[\t ]*(\d{1,3}(?:,\d{3})+(?:\.\d{1,2})?|\d+(?:\.\d{1,2})?)""",
    )
    private val currencyRate = Regex(
        """(?im)^[\t *>-]*rate[\t ]*:[\t ]*(?:usd|cad)[\t ]*\$?[\t ]*(\d{1,3}(?:,\d{3})+(?:\.\d{1,2})?|\d+(?:\.\d{1,2})?)""",
    )
    private val previousLine = Regex("""(?i)\b(?:previous|prior|original|old|voided|superseded)\b""")

    /** The rate a revised / total / currency line states; null when the text has none of them. */
    fun explicitRate(text: String): Double? = listOf(revised, total, currencyRate).firstNotNullOfOrNull { pattern ->
        pattern.findAll(text).firstNotNullOfOrNull { match ->
            if (pattern !== revised && previousLine.containsMatchIn(match.value)) return@firstNotNullOfOrNull null
            ParseUtils.parseMoney(match.groupValues[1]).takeIf { it in MIN_RATE..MAX_RATE }
        }
    }
}
