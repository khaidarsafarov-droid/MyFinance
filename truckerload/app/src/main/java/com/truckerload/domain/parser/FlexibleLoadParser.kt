package com.truckerload.domain.parser

import com.truckerload.domain.money.Money
import com.truckerload.domain.model.Load
import java.util.Locale

/**
 * Fallback parser for pasted / OCR text that is not a full Amazon Relay block.
 * [parseOne] requires a positive rate and at least one pickup or delivery address.
 * [extractFields] fills whatever it can so the add-load form can show editable boxes.
 */
internal object FlexibleLoadParser {

    private val tripIdPatterns = listOf(
        Regex("""Trip\s*ID\s*[:\|]?\s*(T-[A-Z0-9]+)""", RegexOption.IGNORE_CASE),
        Regex("""(?:Trip\s*ID|Load\s*(?:ID|#|Number)|Confirmation(?:\s*(?:#|No\.?|Number))?)\s*[:\|]?\s*([A-Z0-9\-]{4,})""", RegexOption.IGNORE_CASE),
        Regex("""\b(T-[A-Z0-9]{6,})\b""", RegexOption.IGNORE_CASE),
    )
    private val ratePatterns = listOf(
        Regex("""Total\s*Rate\s*[:\s]*\$?\s*([\d.,]+)""", RegexOption.IGNORE_CASE),
        Regex("""Line\s*-?\s*Haul(?:\s*Rate)?\s*[:\s]*\$?\s*([\d.,]+)""", RegexOption.IGNORE_CASE),
        Regex("""All[\s-]?in(?:\s*rate)?\s*[:\s]*\$?\s*([\d.,]+)""", RegexOption.IGNORE_CASE),
        Regex("""(?:Rate|Pay|Оплата|Ставка)\s*[:\s]*\$?\s*([\d.,]+)""", RegexOption.IGNORE_CASE),
        Regex("""\$\s*([\d]{2,}[.,]?\d*)"""),
    )
    private val milesPatterns = listOf(
        Regex("""Total\s*Loaded\s*Miles\s*[:\s]*([\d.,]+)""", RegexOption.IGNORE_CASE),
        // Not a kilometre figure: "Distance: 540 km" is read by the km fallback and converted.
        Regex(
            """(?:Loaded\s*Miles|Miles|Мил[иь]|Distance)\s*[:\s]*([\d.,]+)(?![\d.,])(?!\s*(?:km|км|kilomet))""",
            RegexOption.IGNORE_CASE,
        ),
        Regex("""([\d.,]+)[\t ]*mi\b(?![\t ]*[-–—][\t ]*\d)""", RegexOption.IGNORE_CASE),
    )
    private val pickupPatterns = listOf(
        // FIX: \b on From — otherwise "Platform:" / "Freeform:" can steal the pickup
        Regex(
            """(?:Pu[\s\-]*address|Pickup(?:\s*(?:Location|City))?|\bFrom\b|Origin|Shipper|Погрузка)\s*[:]\s*(.+)""",
            RegexOption.IGNORE_CASE,
        ),
    )
    private val deliveryPatterns = listOf(
        // FIX: \b on To — otherwise "Total Rate:" / "Auto:" can steal the delivery
        Regex(
            """(?:Del[\s\-]*address|Delivery(?:\s*(?:Location|City))?|\bTo\b|Destination|Consignee|Разгрузка)\s*[:]\s*(.+)""",
            RegexOption.IGNORE_CASE,
        ),
    )
    private val cityStateLine = Regex(
        "^[${LatinLetters.LETTER}0-9 .#'\\-/]{2,40},\\s*[A-Za-z]{2}(?:\\s+\\d{5}(?:-\\d{4})?)?$",
    )
    private const val ANYWHERE_CITY = "[${LatinLetters.UPPER}][${LatinLetters.LETTER} .'\\-]{1,32}"
    private val cityStateAnywhere = Regex(
        "\\b($ANYWHERE_CITY,\\s*[A-Za-z]{2}(?:\\s+\\d{5}(?:-\\d{4})?)?)\\b",
    )
    private val standaloneLabel = Regex(
        """^(?:Trip\s*ID|Load\s*(?:ID|#|Number)|Confirmation(?:\s*(?:#|No\.?|Number))?|Total\s*Rate|Line\s*-?\s*Haul(?:\s*Rate)?|All[\s-]?in(?:\s*rate)?|Rate|Pay|Оплата|Ставка|Total\s*Loaded\s*Miles|Loaded\s*Miles|Miles|Мил[иь]|Distance|Pu[\s\-]*address|Pickup(?:\s*(?:Location|City))?|Origin|Shipper|Погрузка|Del[\s\-]*address|Delivery(?:\s*(?:Location|City))?|Destination|Consignee|Разгрузка|Date|Load\s*Date)\s*:?\s*$""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * Parses a single load from pasted or OCR text.
     *
     * @return a [Load] when rate > 0 and at least one address is present; otherwise null.
     */
    fun parseOne(rawMessage: String, nowMillis: Long = System.currentTimeMillis()): Load? {
        val draft = extractFields(rawMessage)
        val rate = draft.parsedRate() ?: return null
        if (rate <= 0.0) return null
        if (draft.pointA.isBlank() && draft.pointB.isBlank()) return null

        val miles = ParseUtils.sanitizeLoadedMiles(draft.parsedMiles(), Money.fromDollars(rate))
        val tripId = draft.tripId.ifBlank {
            ManualLoadFactory.generateTripId(nowMillis, draft.pointA, draft.pointB, rate)
        }
        return ManualLoadFactory.build(
            tripId = tripId,
            date = draft.date,
            rate = rate,
            miles = miles,
            pointA = draft.pointA,
            pointB = draft.pointB,
            rawMessage = rawMessage,
            nowMillis = nowMillis,
        )
    }

    /**
     * Pulls whatever load fields OCR / paste text contains, without requiring a complete load.
     * Does not invent a trip id — empty trip id means the form should leave it optional.
     */
    fun extractFields(rawMessage: String): LoadDraftFields {
        val normalized = TelegramStyledTextNormalizer.normalize(
            rawMessage.replace("\r\n", "\n").trim(),
        )
        if (normalized.isBlank()) return LoadDraftFields()
        val text = joinLabelValueLines(normalized)
        when (MessageClassifier.classify(text)) {
            MessageType.PAYCHECK, MessageType.DIESEL -> return LoadDraftFields()
            else -> Unit
        }

        val generic = RateConTextExtractor.extract(text)
        val rate = firstMoney(text, generic.rate)
        val miles = (firstMiles(text) ?: generic.miles)?.let { rawMiles ->
            ParseUtils.sanitizeLoadedMiles(rawMiles, Money.fromDollars(rate ?: 0.0))
        }
        val labeledPickup = firstLabeled(text, pickupPatterns)
        val labeledDelivery = firstLabeled(text, deliveryPatterns)
        // An explicit "Pu-address:" style label still wins; otherwise the layout-aware extractor, then the
        // old "first city lines" guess.
        val (guessA, guessB) = resolvePoints(text, null, null)
        val pointA = labeledPickup?.takeIf { isPlace(it) } ?: generic.pickup ?: guessA
        val pointB = labeledDelivery?.takeIf { isPlace(it) } ?: generic.delivery ?: guessB
        val tripId = resolveTripId(text, generic.loadId)
        val dayFirst = ParseUtils.detectDayFirst(text)
        val date = ParseUtils.normalizeDate(text, preferDayFirst = dayFirst).takeIf { it.length >= 10 }.orEmpty()

        return LoadDraftFields(
            tripId = tripId,
            date = date,
            rate = LoadDraftFields.formatAmount(rate ?: 0.0),
            miles = LoadDraftFields.formatAmount(miles ?: 0.0),
            pointA = pointA,
            pointB = pointB,
        )
    }

    /** Turns OCR "Total Rate\n$2500" into "Total Rate: $2500" so labeled regexes match. */
    internal fun joinLabelValueLines(text: String): String {
        val lines = text.split('\n')
        if (lines.size < 2) return text
        val out = ArrayList<String>(lines.size)
        var index = 0
        while (index < lines.size) {
            val current = lines[index]
            val next = lines.getOrNull(index + 1)?.trim().orEmpty()
            if (standaloneLabel.matches(current.trim()) && isJoinableValue(next)) {
                val label = current.trim().trimEnd(':').trim()
                out += "$label: $next"
                index += 2
            } else {
                out += current
                index += 1
            }
        }
        return out.joinToString("\n")
    }

    private fun isJoinableValue(next: String): Boolean {
        if (next.isBlank() || next.length > 80) return false
        if (standaloneLabel.matches(next)) return false
        return true
    }

    private val notRateLine = Regex(
        """mile|gallon|gal\b|deduct|fee|tax|surcharge|percent|%|per\s*mile|\brpm\b|ppg|#\s*\d|""" +
            """\blate\b|penalt|no\s+update|photos?\b|\bfines?\b|\bfined\b|chargeback""",
        RegexOption.IGNORE_CASE,
    )

    private const val MIN_SPECIFIC_RATE = 50.0
    private val KM_FALLBACK_MILES = KilometerMiles.KM_MIN_MILES..KilometerMiles.KM_MAX_MILES

    /** Specific labels win. A bare dollar or a generic "Pay:" on a miles/fee line is skipped. */
    private fun firstMoney(text: String, generic: Double?): Double? {
        RateSignals.explicitRate(text)?.let { return it }
        val looseFrom = ratePatterns.size - 2
        return ratePatterns.indices.firstNotNullOfOrNull { index ->
            // The layout-aware total slots in right after the explicit "Total Rate" label.
            if (index == 1 && generic != null) generic else moneyFor(text, index, looseFrom, generic != null)
        }
    }

    private fun moneyFor(text: String, index: Int, looseFrom: Int, hasGeneric: Boolean): Double? =
        ratePatterns[index].findAll(text).firstNotNullOfOrNull { match ->
            val value = ParseUtils.parseMoney(match.groupValues[1]).takeIf { it > 0.0 }
            val skipTiny = index < looseFrom && hasGeneric && (value ?: 0.0) < MIN_SPECIFIC_RATE
            val skipLine = index >= looseFrom && notRateLine.containsMatchIn(lineAt(text, match.range.first))
            value.takeUnless { skipTiny || skipLine }
        }

    /** An id needs a digit ("LOAD", "CARRIER" are label words); the layout-aware id is the fallback. */
    private fun resolveTripId(text: String, genericId: String?): String =
        (
            ParseUtils.firstMatch(text, tripIdPatterns)?.takeIf { id -> id.any { it.isDigit() } }
                ?: genericId
                ?: ParseUtils.firstMatch(text, tripIdPatterns)
            )?.uppercase(Locale.US).orEmpty()

    /** Rejects a "pickup" that is really a date, a time or a column-spaced fragment. */
    private fun isPlace(value: String?): Boolean = !value.isNullOrBlank() &&
        !Regex("""\d{1,2}:\d{2}|\d{1,2}/\d{1,2}/\d{2,4}|\s{3,}|\*|^\d{1,2}$""").containsMatchIn(value)

    private fun lineAt(text: String, index: Int): String {
        if (index !in text.indices) return ""
        val start = text.lastIndexOf('\n', index - 1).let { if (it < 0) 0 else it + 1 }
        val end = text.indexOf('\n', index).let { if (it < 0) text.length else it }
        return text.substring(start, end)
    }

    internal fun firstMiles(text: String): Double? =
        milesPatterns.mapNotNull { pattern ->
            pattern.findAll(text).mapNotNull { match ->
                ParseUtils.parseMiles(match.groupValues[1]).takeIf { it > 0.0 }
            }.maxOrNull()
        }.maxOrNull() ?: KilometerMiles.firstAsMiles(text, KM_FALLBACK_MILES)

    private val dateOnlyValue = Regex("""^\d{1,2}[./-]\d{1,2}[./-]\d{2,4}$""")

    private fun looksLikeDateOnly(value: String): Boolean = dateOnlyValue.matches(value.trim())

    private fun firstLabeled(text: String, patterns: List<Regex>): String? {
        for (pattern in patterns) {
            val match = pattern.find(text) ?: continue
            val first = match.groupValues[1].trim()
            if (first.isNotBlank() && !looksLikeDateOnly(first)) {
                val extra = followingAddressLines(text, match.range.last)
                return listOf(first, extra).filter { it.isNotBlank() }.joinToString(", ")
            }
        }
        return null
    }

    private fun followingAddressLines(text: String, afterIndex: Int): String {
        val rest = text.substring(afterIndex.coerceAtMost(text.length)).trimStart('\n', '\r')
        val next = rest.lineSequence().firstOrNull()?.trim().orEmpty()
        if (next.isBlank() || next.contains(':')) return ""
        return if (cityStateLine.matches(next)) next else ""
    }

    private fun resolvePoints(
        text: String,
        labeledPickup: String?,
        labeledDelivery: String?,
    ): Pair<String, String> {
        if (!labeledPickup.isNullOrBlank() || !labeledDelivery.isNullOrBlank()) {
            return labeledPickup.orEmpty() to labeledDelivery.orEmpty()
        }
        val fromLines = text.lineSequence()
            .map { it.trim() }
            .filter { cityStateLine.matches(it) }
            .toList()
        val cities = fromLines.ifEmpty {
            cityStateAnywhere.findAll(text).map { it.groupValues[1].trim() }.distinct().toList()
        }
        return when {
            cities.size >= 2 -> cities.first() to cities.last()
            cities.size == 1 -> cities.first() to ""
            else -> "" to ""
        }
    }
}
