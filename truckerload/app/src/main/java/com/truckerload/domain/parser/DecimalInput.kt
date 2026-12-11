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
 * The one parser for amounts, miles and gallons typed by the driver, pasted, or read by OCR.
 *
 * US thousands stay thousands: `2,500` is 2500 and `120,000` is 120000. A comma with three
 * digits is a decimal only when the caller says so ([NumberKind.UNIT_PRICE] / [NumberKind.GALLONS]:
 * `3,899` → 3.899, `120,543` → 120.543) or when a leading zero makes thousands impossible (`0,500` → 0.5).
 *
 * Also accepts `($50.00)`, `50.00-`, `-$4.50`, and edge currency (`$`, `USD`, `CAD`, `EUR`, `CA$`, `C$`, `€`).
 * Currency glued inside a token (`12USD34`) is rejected. Spaces are a thousands separator only
 * when every group after the first has exactly three digits (`2 500` → 2500, `12 34` → null).
 */
object DecimalInput {

    fun parse(raw: String?): Double? = parse(raw, NumberKind.MONEY)

    fun parse(raw: String?, kind: NumberKind): Double? = parseDetailed(raw, kind)?.value

    /**
     * Same cleaning as [parse], kept as text so money can be read in cents
     * without a [Double] round trip.
     */
    fun canonical(raw: String?): String? = parseDetailed(raw, NumberKind.MONEY)?.canonical

    fun parseDetailed(raw: String?, kind: NumberKind): ParsedNumber? {
        if (raw == null) return null
        var body = raw
            .replace('\u00A0', ' ')
            .replace('\u2009', ' ')
            .replace('\u202F', ' ')
            .replace('\u2212', '-')
            .trim()
        if (body.isEmpty() || body.contains('\n') || body.contains('\r')) return null
        body = stripEdgeCurrency(body)
        if (body.isEmpty()) return null

        var negative = false
        when {
            body.startsWith("+") -> body = body.substring(1).trim()
            body.startsWith("-") -> {
                negative = true
                body = body.substring(1).trim()
            }
            body.endsWith("-") && body.count { it == '-' } == 1 -> {
                negative = true
                body = body.dropLast(1).trim()
            }
            body.startsWith("(") && body.endsWith(")") && body.length > 2 -> {
                negative = true
                body = body.substring(1, body.length - 1).trim()
            }
        }
        body = stripEdgeCurrency(body)
        if (body.isEmpty()) return null

        if (body.contains(' ')) {
            val parts = body.split(' ').filter { it.isNotEmpty() }
            if (!isSpacedThousands(parts)) return null
            body = parts.joinToString("")
        }
        if (body.isEmpty() || body.any { !it.isDigit() && it != ',' && it != '.' }) return null
        if (body.count { it.isDigit() } > MAX_DIGITS) return null

        val warnings = linkedSetOf<NumberWarning>()
        val normalized = normalizeSeparators(body, kind, warnings) ?: return null
        val magnitude = normalized.toDoubleOrNull() ?: return null
        if (!magnitude.isFinite()) return null
        val canonical = if (negative && magnitude != 0.0) "-$normalized" else normalized
        val value = if (negative && magnitude != 0.0) -magnitude else magnitude
        return ParsedNumber(
            value = value,
            canonical = canonical,
            negative = negative && value != 0.0,
            kind = kind,
            warnings = warnings,
        )
    }

    private fun stripEdgeCurrency(raw: String): String {
        var s = raw.trim()
        while (s.isNotEmpty()) {
            val next = EDGE_CURRENCY.replace(s, "").trim()
            if (next == s) return s
            s = next
        }
        return s
    }

    /**
     * `2 500` and `1 234.50` are thousands. `12 34` and `100\n200` are column glue and are rejected.
     */
    private fun isSpacedThousands(parts: List<String>): Boolean {
        if (parts.size < 2) return false
        val head = parts.dropLast(1)
        val tail = parts.last()
        if (head.any { !it.all(Char::isDigit) }) return false
        if (head.first().length !in 1..3) return false
        if (head.drop(1).any { it.length != 3 }) return false
        val tailOk = Regex("""\d{3}(?:[.,]\d+)?""").matches(tail)
        return tailOk
    }

    private fun normalizeSeparators(
        body: String,
        kind: NumberKind,
        warnings: MutableSet<NumberWarning>,
    ): String? {
        val lastComma = body.lastIndexOf(',')
        val lastDot = body.lastIndexOf('.')
        return when {
            lastComma >= 0 && lastDot >= 0 -> {
                val decimal = if (lastComma > lastDot) ',' else '.'
                val grouping = if (decimal == ',') '.' else ','
                if (body.indexOf(decimal) != body.lastIndexOf(decimal)) return null
                val integerSide = body.substring(0, body.lastIndexOf(decimal))
                if (!groupsOfThree(integerSide, grouping)) return null
                body.replace(grouping.toString(), "").replace(decimal, '.')
            }
            lastComma >= 0 -> singleSeparator(body, ',', commaIsDecimal(body, lastComma, kind, warnings))
            lastDot >= 0 -> singleSeparator(body, '.', dotIsDecimal(body, lastDot))
            else -> body
        }
    }

    private fun commaIsDecimal(
        body: String,
        commaAt: Int,
        kind: NumberKind,
        warnings: MutableSet<NumberWarning>,
    ): Boolean {
        val after = digitsAfter(body, commaAt)
        if (body.count { it == ',' } != 1) return after in 1..2
        val leadingZero = body[0] == '0'
        return when (kind) {
            NumberKind.UNIT_PRICE -> {
                if (after == 3 && !leadingZero) warnings += NumberWarning.AMBIGUOUS_THREE_DIGIT_COMMA
                after in 1..4
            }
            NumberKind.GALLONS -> {
                // `1,250` stays one thousand two hundred fifty gallons. `120,543` and `0,500` are decimals.
                val thousandsTriplet = commaAt == 1 && after == 3 && !leadingZero
                if (after == 3 && !thousandsTriplet) warnings += NumberWarning.AMBIGUOUS_THREE_DIGIT_COMMA
                after in 1..4 && !thousandsTriplet
            }
            NumberKind.MONEY, NumberKind.MILES, NumberKind.QUANTITY -> {
                if (leadingZero && after == 3) {
                    warnings += NumberWarning.LEADING_ZERO_DECIMAL
                    true
                } else {
                    after != 3
                }
            }
        }
    }

    private fun dotIsDecimal(body: String, dotAt: Int): Boolean {
        val count = body.count { it == '.' }
        if (count == 1) return true
        return digitsAfter(body, dotAt) in 1..2 && groupsOfThree(body.substring(0, dotAt), '.')
    }

    private fun singleSeparator(body: String, separator: Char, singleIsDecimal: Boolean): String? {
        val count = body.count { it == separator }
        val last = body.lastIndexOf(separator)
        val lastIsDecimal = if (count == 1) singleIsDecimal else digitsAfter(body, last) in 1..2
        if (!lastIsDecimal) {
            if (!groupsOfThree(body, separator)) return null
            return body.replace(separator.toString(), "")
        }
        val integerPart = body.substring(0, last)
        if (count > 1 && !groupsOfThree(integerPart, separator)) return null
        return integerPart.replace(separator.toString(), "") + "." + body.substring(last + 1)
    }

    /** Every group after the first has exactly three digits. `1,23,456` is rejected. */
    private fun groupsOfThree(body: String, separator: Char): Boolean {
        if (!body.contains(separator)) return body.all(Char::isDigit)
        val parts = body.split(separator)
        if (parts.any { it.isEmpty() || !it.all(Char::isDigit) }) return false
        if (parts.first().length !in 1..3) return false
        return parts.drop(1).all { it.length == 3 }
    }

    private fun digitsAfter(body: String, index: Int): Int = body.length - index - 1

    private val EDGE_CURRENCY = Regex(
        """(?i)(?:^(?:USD|CAD|EUR|CA\$|C\$|\$|€)\s*|\s*(?:USD|CAD|EUR|CA\$|C\$|\$|€)$)""",
    )

    private const val MAX_DIGITS = 15
}

enum class NumberKind {
    /** `2,500` = 2500. Three digits after one comma are thousands, except `0,500` = 0.5. */
    MONEY,

    /** Pump price. `3,899` = 3.899. */
    UNIT_PRICE,

    /** Fuel volume. `120,543` = 120.543. `1,250` stays 1250. */
    GALLONS,

    MILES,
    QUANTITY,
}

enum class NumberWarning {
    AMBIGUOUS_THREE_DIGIT_COMMA,
    LEADING_ZERO_DECIMAL,
}

data class ParsedNumber(
    val value: Double,
    val canonical: String,
    val negative: Boolean,
    val kind: NumberKind,
    val warnings: Set<NumberWarning> = emptySet(),
)
