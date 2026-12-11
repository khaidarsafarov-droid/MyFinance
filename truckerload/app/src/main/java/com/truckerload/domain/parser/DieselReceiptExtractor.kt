@file:Suppress(
    "ktlint",
    "MagicNumber",
    "ReturnCount",
    "MaxLineLength",
    "CyclomaticComplexMethod",
    "LoopWithTooManyJumpStatements",
)

package com.truckerload.domain.parser

import java.util.Locale

/** Optional fields read from a pump display or paper fuel receipt. Missing values stay null. */
data class DieselReceiptFields(
    val gallons: Double? = null,
    val pricePerGallon: Double? = null,
    val discountPricePerGallon: Double? = null,
    val totalAmount: Double? = null,
    val location: String? = null,
    val vendor: String? = null,
    /** Receipt transaction date (yyyy-MM-dd) or null when the receipt has none. */
    val date: String? = null,
    val confidence: Double = 1.0,
    val decision: ReviewDecision = ReviewDecision.AUTO_ACCEPT,
    val uncertainFields: List<String> = emptyList(),
) {
    val hasAnyField: Boolean
        get() = gallons != null ||
            pricePerGallon != null ||
            discountPricePerGallon != null ||
            totalAmount != null ||
            !location.isNullOrBlank() ||
            !vendor.isNullOrBlank()
}

/**
 * Best-effort OCR harvest for diesel gallons / PPG. Unlike [DieselTextParser], this does **not**
 * require a fuel keyword plus a labeled total — pump screens often show only gallons and price.
 */
object DieselReceiptExtractor {

    private val fuelProduct = Regex(
        """diesel|ulsd|#2|fuel|топлив|дизел|reefer""",
        RegexOption.IGNORE_CASE,
    )
    private val gallonsInline = listOf(
        Regex("""([\d]{1,3}(?:[.,]\d{1,4})?)[ \t]*(?:gal(?:lons?)?|gals?|гл)(?![\p{L}\d_])""", RegexOption.IGNORE_CASE),
        Regex(
            """(?:^|[\n\s])(?:gallons?|gals?|sale\s*gals?|volume|объем|галлоны?)\s*[:\-]?\s*\$?\s*([\d]{1,3}(?:[.,]\d{1,4})?)""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE),
        ),
        Regex("""([\d]{1,3}(?:[.,]\d{1,4})?)[ \t]+G(?:AL)?S?\b""", RegexOption.IGNORE_CASE),
    )
    private val qtyInline = listOf(
        Regex(
            """(?:qty|quantity)\s*[:\-]?\s*([\d]{1,3}(?:[.,]\d{1,4})?)""",
            RegexOption.IGNORE_CASE,
        ),
    )
    private val ppgInline = listOf(
        Regex(
            """(?:price\s*/?\s*gal(?:lon)?s?|price\s*per\s*gal(?:lon)?s?|ppg|ppu|unit\s*price|\$\s*/\s*gal|цена\s*за\s*гал(?:лон)?)\s*[:\-]?\s*\$?\s*([\d]{1,2}(?:[.,]\d{1,4})?)""",
            RegexOption.IGNORE_CASE,
        ),
        Regex("""(?:Price|PPG|PPU|@\s*)\$?\s*([\d.]+)\s*(?:/|\s*per\s*)?\s*g(?:al)?""", RegexOption.IGNORE_CASE),
        Regex("""\$\s*([\d]{1,2}\.\d{2,3})\s*/\s*g(?:al)?""", RegexOption.IGNORE_CASE),
    )
    private val discountInline = listOf(
        Regex(
            """(?:disc(?:ount)?(?:ed)?\s*(?:price|ppg)|fleet\s*price|cash\s*price|цена\s*со\s*скидкой)\s*[:\-]?\s*\$?\s*([\d]{1,2}(?:[.,]\d{1,4})?)""",
            RegexOption.IGNORE_CASE,
        ),
    )
    private val totalInline = listOf(
        Regex(
            """(?:Total\s*Amount|Amount\s*Due|Fuel\s*Total|Diesel\s*Total|Pump\s*Total|Fuel\s*(?:Sale|Amount)|Sale\s*(?:Amount|Total)|Итого)\s*[:\s]*\$?\s*([\d,]+\.?\d*)""",
            RegexOption.IGNORE_CASE,
        ),
        Regex(
            """^\s*(?:Total|SALE|AMT|AMOUNT)\s*[:\s]*\$?\s*([\d,]+\.?\d*)\s*$""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE),
        ),
    )
    private val locationInline = listOf(
        Regex("""(?:Location|Store|Station|АЗС)\s*[:\s]*([^\n]+)""", RegexOption.IGNORE_CASE),
        Regex("""(?:Merchant|Vendor)\s*[:\s]*([^\n]+)""", RegexOption.IGNORE_CASE),
    )
    private val cityState = Regex(
        """\b([A-Z][A-Za-z]+(?:[\s\-'][A-Z][A-Za-z]+)*)\,\s*([A-Z]{2})(?:\s+\d{5}(?:-\d{4})?)?\b""",
    )
    private val explicitGallonsCue = Regex(
        """gallons?|gals?|sale\s*gals?|volume|объем|галлон""",
        RegexOption.IGNORE_CASE,
    )
    private val qtyCue = Regex("""\bqty\b|quantity""", RegexOption.IGNORE_CASE)
    private val ppgCue = Regex(
        """price\s*/?\s*gal|price\s*per\s*gal|ppg|ppu|unit\s*price|\$\s*/\s*g|цена\s*за\s*гал""",
        RegexOption.IGNORE_CASE,
    )
    private val discountCue = Regex(
        """disc(?:ount)?|fleet\s*price|cash\s*price|скидк""",
        RegexOption.IGNORE_CASE,
    )
    private val totalCue = Regex(
        """total|amount\s*due|итого|pump\s*total|fuel\s*sale|fuel\s*amount|sale\s*amount|\bsale\b|\bamt\b""",
        RegexOption.IGNORE_CASE,
    )
    private val numberToken = Regex("""\$?\s*([\d]{1,4}(?:[.,]\d{1,4})?)""")

    private val knownStops = listOf(
        Regex("""love'?s""", RegexOption.IGNORE_CASE) to "Love's Travel Stop",
        Regex("""flying\s*j""", RegexOption.IGNORE_CASE) to "Flying J",
        Regex("""\bpilot\b""", RegexOption.IGNORE_CASE) to "Pilot",
        Regex("""travelcenters|\bta\s*express\b|\bta\b""", RegexOption.IGNORE_CASE) to "TA",
        Regex("""\bpetro\b""", RegexOption.IGNORE_CASE) to "Petro",
        Regex("""speedway""", RegexOption.IGNORE_CASE) to "Speedway",
        Regex("""maverik""", RegexOption.IGNORE_CASE) to "Maverik",
        Regex("""quik\s*trip|(?<!\d\s)\bqt\b""", RegexOption.IGNORE_CASE) to "QuikTrip",
        Regex("""race\s*trac""", RegexOption.IGNORE_CASE) to "RaceTrac",
        Regex("""circle\s*k""", RegexOption.IGNORE_CASE) to "Circle K",
        Regex("""sheetz""", RegexOption.IGNORE_CASE) to "Sheetz",
        Regex("""wawa""", RegexOption.IGNORE_CASE) to "Wawa",
        Regex("""thornton""", RegexOption.IGNORE_CASE) to "Thorntons",
        Regex("""kum\s*[&n]\s*go""", RegexOption.IGNORE_CASE) to "Kum & Go",
        Regex("""sapp\s*bros""", RegexOption.IGNORE_CASE) to "Sapp Bros",
        Regex("""ambest""", RegexOption.IGNORE_CASE) to "Ambest",
    )

    fun extract(text: String): DieselReceiptFields {
        val raw = text.trim()
        if (raw.isBlank()) return DieselReceiptFields()

        var gallons = firstPositive(raw, gallonsInline, ::asGallons)
        if (gallons == null && fuelProduct.containsMatchIn(raw)) {
            gallons = firstPositive(raw, qtyInline, ::asGallons)
        }
        var ppg = firstPositive(raw, ppgInline, ::asPpg)
        var discount = firstPositive(raw, discountInline, ::asPpg)
        var total = firstPositive(raw, totalInline) { ParseUtils.parseMoney(it).takeIf(::isTotal) }

        val lines = raw.lines().map { it.trim() }.filter { it.isNotEmpty() }
        harvestAdjacent(lines) { g, p, d, t ->
            if (gallons == null) gallons = g
            if (ppg == null) ppg = p
            if (discount == null) discount = d
            if (total == null) total = t
        }

        val gallonsSoFar = gallons
        val ppgSoFar = ppg
        val totalSoFar = total
        if (gallonsSoFar == null && totalSoFar != null && ppgSoFar != null && ppgSoFar > 0.0) {
            gallons = asGallons(totalSoFar / ppgSoFar)
        }
        val gallonsAfter = gallons
        if (ppgSoFar == null && totalSoFar != null && gallonsAfter != null && gallonsAfter > 0.0) {
            ppg = asPpg(totalSoFar / gallonsAfter)
        }

        val vendor = findVendor(raw)
        val labeledLocation = ParseUtils.firstMatch(raw, locationInline)?.trim()?.takeIf { it.isNotBlank() }
        val cityStateLine = cityState.find(raw)?.value?.trim()
        val location = buildLocation(labeledLocation, vendor, cityStateLine ?: cityStateWithoutComma(raw))

        return assess(
            reconcile(
                DieselReceiptFields(
                    gallons = gallons,
                    pricePerGallon = ppg,
                    discountPricePerGallon = discount,
                    totalAmount = total,
                    location = location,
                    vendor = vendor,
                    date = DieselTextParser.receiptDate(raw),
                ),
                raw,
            ),
        )
    }

    /** List price stays the pump price. A discounted total does not replace it. */
    private fun assess(fields: DieselReceiptFields): DieselReceiptFields {
        if (!fields.hasAnyField) return fields
        val score = when {
            fields.gallons != null && fields.totalAmount != null &&
                (fields.pricePerGallon != null || fields.discountPricePerGallon != null) -> {
                val listScore = fields.pricePerGallon?.let {
                    AmountCrossCheck.productConfidence(fields.gallons, it, fields.totalAmount)
                } ?: 0.0
                val discScore = fields.discountPricePerGallon?.let {
                    AmountCrossCheck.productConfidence(fields.gallons, it, fields.totalAmount)
                } ?: 0.0
                maxOf(listScore, discScore)
            }
            fields.gallons != null && fields.pricePerGallon != null -> 0.80
            else -> 0.70
        }
        val largeFill = fields.gallons != null && fields.gallons > LARGE_FILL_GALLONS
        val uncertain = buildList {
            if (score < ParseConfidence.AUTO_ACCEPT_MIN) {
                if (fields.gallons != null) add("gallons")
                if (fields.pricePerGallon != null) add("pricePerGallon")
                if (fields.totalAmount != null) add("totalAmount")
            }
            if (largeFill) add("gallons")
        }
        val scored = ParseConfidence.decide(score, hasParsedValue = true)
        val decision = if (largeFill && scored == ReviewDecision.AUTO_ACCEPT) {
            ReviewDecision.NEEDS_REVIEW
        } else {
            scored
        }
        return fields.copy(
            confidence = score,
            decision = decision,
            uncertainFields = uncertain.distinct(),
        )
    }

    /**
     * Gallons × price must land on the total. A grade such as diesel #2 is not a gallon count;
     * when it disagrees with the receipt, the gallons are rebuilt from total ÷ price.
     */
    internal fun reconcile(fields: DieselReceiptFields, text: String): DieselReceiptFields {
        val list = fields.pricePerGallon
        val saneDiscount = fields.discountPricePerGallon?.takeUnless { list != null && it > list }
        val fields = if (saneDiscount == fields.discountPricePerGallon) fields else fields.copy(discountPricePerGallon = saneDiscount)
        val gallons = fields.gallons ?: return fields
        val price = fields.pricePerGallon ?: fields.discountPricePerGallon ?: return fields
        val total = fields.totalAmount ?: return fields
        if (close(gallons * price, total)) {
            return if (fields.pricePerGallon == null) fields.copy(pricePerGallon = price) else fields
        }
        val discount = fields.discountPricePerGallon
        if (discount != null && fields.pricePerGallon != null && close(gallons * discount, total)) {
            return fields
        }
        val grade = gallons <= GRADE_GALLONS_MAX && fuelGrade.containsMatchIn(text)
        if (!grade) return fields
        val rebuilt = asGallons(total / price)
        return fields.copy(gallons = rebuilt)
    }

    private fun close(product: Double, total: Double): Boolean {
        val gap = kotlin.math.abs(product - total)
        return gap <= 0.75 || gap <= total * 0.02
    }

    private fun harvestAdjacent(
        lines: List<String>,
        sink: (Double?, Double?, Double?, Double?) -> Unit,
    ) {
        var gallons: Double? = null
        var ppg: Double? = null
        var discount: Double? = null
        var total: Double? = null
        // A DEF block ("DEF / GALLONS / 8.500 / PRICE/GAL / 3.499") runs until a fuel line or the total.
        var inDefBlock = false
        for (i in lines.indices) {
            val line = lines[i]
            if (isDefItem(line)) {
                inDefBlock = true
                continue
            }
            if (inDefBlock) {
                if (!fuelProduct.containsMatchIn(line) && !isTotalLine(line)) continue
                inDefBlock = false
            }
            val next = lines.getOrNull(i + 1).orEmpty()
            val hereGallons = firstNumber(line, NumberKind.GALLONS)
            val belowGallons = firstNumber(next, NumberKind.GALLONS)
            val herePrice = firstNumber(line, NumberKind.UNIT_PRICE)
            val belowPrice = firstNumber(next, NumberKind.UNIT_PRICE)
            val belowMoney = firstNumber(next, NumberKind.MONEY)
            val prev = lines.getOrNull(i - 1).orEmpty()
            val meta = metaLine.containsMatchIn(line)
            when {
                isDefItem(line) -> Unit
                isGallonsLine(line, prev, next) && belowGallons != null && !isDefItem(next) ->
                    gallons = gallons ?: asGallons(belowGallons)
                isGallonsLine(next, line, lines.getOrNull(i + 2).orEmpty()) && hereGallons != null && !meta &&
                    !isDefItem(next) ->
                    gallons = gallons ?: asGallons(hereGallons)
                isPpgLine(line) && belowPrice != null -> ppg = ppg ?: asPpg(belowPrice)
                isPpgLine(next) && herePrice != null && !meta -> ppg = ppg ?: asPpg(herePrice)
                isDiscountLine(line) && belowPrice != null && belowPrice < (ppg ?: Double.MAX_VALUE) ->
                    discount = discount ?: asPpg(belowPrice)
                isTotalLine(line) && belowMoney != null && !line.trimStart().startsWith("-") ->
                    total = total ?: asTotal(belowMoney)
            }
        }
        sink(gallons, ppg, discount, total)
    }

    private fun findVendor(text: String): String? {
        for ((pattern, label) in knownStops) {
            if (pattern.containsMatchIn(text)) return label
        }
        return ParseUtils.firstMatch(text, locationInline)?.trim()?.takeIf { it.isNotBlank() }
            ?.takeIf { !it.contains("location", ignoreCase = true) }
    }

    private fun buildLocation(labeled: String?, vendor: String?, cityStateLine: String?): String? {
        val parts = listOfNotNull(
            vendor,
            labeled?.takeIf { vendor == null || !it.contains(vendor, ignoreCase = true) },
            cityStateLine,
        ).map { it.trim() }.filter { it.isNotBlank() }.distinct()
        return parts.joinToString(", ").takeIf { it.isNotBlank() }
    }

    private fun firstPositive(
        text: String,
        patterns: List<Regex>,
        convert: (String) -> Double?,
    ): Double? {
        val defLines = defBlockLines(text)
        for (pattern in patterns) {
            for (match in pattern.findAll(text)) {
                val line = lineAt(text, match.range.first)
                if (isDefItem(line)) continue
                val start = match.range.first + match.value.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
                if (text.substring(0, start).count { it == '\n' } in defLines) continue
                val raw = match.groupValues.getOrNull(1) ?: continue
                convert(raw)?.let { return it }
            }
        }
        return null
    }

    /** Line numbers inside a multi-line DEF block, from the DEF line to the next fuel line or total. */
    private fun defBlockLines(text: String): Set<Int> {
        val result = mutableSetOf<Int>()
        var inBlock = false
        text.lines().forEachIndexed { index, line ->
            when {
                isDefItem(line) -> {
                    inBlock = true
                    result += index
                }
                inBlock && (fuelProduct.containsMatchIn(line) || isTotalLine(line)) -> inBlock = false
                inBlock -> result += index
            }
        }
        return result
    }

    private fun firstNumber(line: String, kind: NumberKind): Double? {
        val match = numberToken.find(line) ?: return null
        if (match.value.trimStart().startsWith("-")) return null
        val raw = match.groupValues.getOrNull(1) ?: return null
        return DecimalInput.parse(raw, kind)?.takeIf { it > 0.0 }
    }

    private fun isGallonsLine(line: String, previous: String = "", next: String = ""): Boolean {
        if (ppgCue.containsMatchIn(line)) return false
        if (explicitGallonsCue.containsMatchIn(line)) return true
        if (!qtyCue.containsMatchIn(line)) return false
        return fuelProduct.containsMatchIn(line) ||
            fuelProduct.containsMatchIn(previous) ||
            fuelProduct.containsMatchIn(next)
    }

    private fun isPpgLine(line: String): Boolean = ppgCue.containsMatchIn(line)

    private fun isDiscountLine(line: String): Boolean =
        discountCue.containsMatchIn(line) && !isPpgLine(line) && !explicitGallonsCue.containsMatchIn(line)

    private fun isTotalLine(line: String): Boolean =
        totalCue.containsMatchIn(line) && !explicitGallonsCue.containsMatchIn(line) && !isPpgLine(line)

    private fun asGallons(value: Double): Double? = value.takeIf { it in GALLONS_MIN..GALLONS_MAX }
    private fun asGallons(raw: String): Double? =
        DecimalInput.parse(raw, NumberKind.GALLONS)?.takeIf { it > 0.0 }?.let(::asGallons)
    private fun asPpg(value: Double): Double? = value.takeIf { it in PPG_MIN..PPG_MAX }
    private fun asPpg(raw: String): Double? =
        DecimalInput.parse(raw, NumberKind.UNIT_PRICE)?.takeIf { it > 0.0 }?.let(::asPpg)
    private fun asTotal(value: Double): Double? = value.takeIf(::isTotal)
    private fun isTotal(value: Double): Boolean = value in TOTAL_MIN..TOTAL_MAX

    fun formatField(value: Double, maxDecimals: Int = 3): String {
        val text = String.format(Locale.US, "%.${maxDecimals}f", value)
        return text.trimEnd('0').trimEnd('.')
    }

    private val fuelGrade = Regex(
        """(?i)(?:diesel|ulsd)\s*#\s*[12]|#\s*[12]\s*(?:diesel|ulsd)|\bgrade\b""",
    )
    private val metaLine = Regex("""(?i)\b(?:pump|lane|store|card|auth|tran|invoice)\b""")
    private val defItem = Regex("""(?i)\b(?:def|adblue|ad[\s-]?blue|blue[\s-]?def)\b|diesel\s*exhaust|мочевин""")
    private val cityStateLoose = Regex(
        """^\s*([A-Z][A-Za-z]+(?:[ \t\-'][A-Z][A-Za-z]+)*)[ \t]+([A-Z]{2})[ \t]+(\d{5}(?:-\d{4})?|[A-Z]\d[A-Z][ \t]?\d[A-Z]\d)\s*$""",
    )
    private val nonLocationCue = Regex("""(?i)\b(?:id|driver|trans|auth|store|card|pump|lane|invoice|unit|truck)\b""")

    private fun isDefItem(line: String): Boolean = defItem.containsMatchIn(line)

    private fun lineAt(text: String, index: Int): String {
        val start = text.lastIndexOf('\n', (index - 1).coerceAtLeast(0)).let { if (it < 0) 0 else it + 1 }
        val end = text.indexOf('\n', index).let { if (it < 0) text.length else it }
        return text.substring(start, end)
    }

    private fun cityStateWithoutComma(text: String): String? =
        text.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !nonLocationCue.containsMatchIn(it) }
            .mapNotNull { line -> cityStateLoose.matchEntire(line) }
            .firstOrNull { match -> match.groupValues[2] in StateCodes.all }
            ?.value

    /** Only #1 and #2 are diesel grades, so only a 1 or 2 "gallon" reading can be the grade. */
    private const val GRADE_GALLONS_MAX = 2.0
    private const val GALLONS_MIN = 0.1
    private const val GALLONS_MAX = 600.0
    private const val LARGE_FILL_GALLONS = 350.0
    private const val PPG_MIN = 0.5
    private const val PPG_MAX = 12.0
    private const val TOTAL_MIN = 1.0
    private const val TOTAL_MAX = 8_000.0
}
