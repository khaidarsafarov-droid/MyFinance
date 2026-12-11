package com.truckerload.domain.parser

/**
 * Carrier / company that issued a settlement: a labeled line ("Carrier: …") or, failing that,
 * a company-looking line (LLC, Inc, Logistics, Trucking…) near the top of the statement.
 */
internal object PaycheckCarrierName {

    private val labeled = Regex(
        """(?im)^\s*(?:Carrier|Company|Paid\s*By|Payer|Employer|Motor\s*Carrier)(?:\s*Name)?\s*:\s*([^\n]{2,60})$""",
    )
    private val companySuffix = Regex(
        """\b(LLC|L\.L\.C\.|INC\.?|CORP\.?|CORPORATION|LTD|CO\.|LOGISTICS|TRUCKING|TRANSPORT|TRANSPORTATION|""" +
            """FREIGHT|EXPRESS|LINES|CARRIERS?|HAULING)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val notAName = Regex(
        """settlement|statement|summary|deduction|total|payee|driver|period|date|page|amount|\d{3,}|[${'$'}@]""",
        RegexOption.IGNORE_CASE,
    )

    fun find(text: String): String? {
        labeled.find(text)?.groupValues?.getOrNull(1)?.let(::clean)?.let { return it }
        return text.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .take(HEADER_WINDOW)
            .firstOrNull { line ->
                line.length in MIN_LENGTH..MAX_LENGTH &&
                    companySuffix.containsMatchIn(line) &&
                    !notAName.containsMatchIn(line)
            }
            ?.let(::clean)
    }

    private fun clean(raw: String): String? =
        raw.trim().trimEnd(',', ';', '.').replace(Regex("""\s+"""), " ")
            .takeIf { it.length in MIN_LENGTH..MAX_LENGTH }

    private const val HEADER_WINDOW = 8
    private const val MIN_LENGTH = 3
    private const val MAX_LENGTH = 60
}
