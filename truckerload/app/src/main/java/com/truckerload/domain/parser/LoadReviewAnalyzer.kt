package com.truckerload.domain.parser

import java.time.LocalDate

/** How sure the parser is about one field: LOW values are highlighted for the driver to check. */
enum class FieldConfidence { HIGH, MEDIUM, LOW }

/** Things worth a second look before saving, independent of missing fields. */
enum class ReviewFlag { RPM_LOW, RPM_HIGH, REVISED, PICKUP_AFTER_DELIVERY, STOP_ORDER }

data class TimeWindowText(val date: LocalDate?, val start: String?, val end: String?)

/** Review data for a parsed draft: per-field confidence, warnings, broker and appointment windows. */
data class LoadReview(
    val confidence: Map<LoadField, FieldConfidence>,
    val flags: Set<ReviewFlag>,
    val broker: String?,
    val pickupWindow: TimeWindowText?,
    val deliveryWindow: TimeWindowText?,
) {
    /** Filled fields the driver should double-check (blank ones are covered by completeness). */
    val lowConfidence: Set<LoadField> get() = confidence.filterValues { it == FieldConfidence.LOW }.keys
}

object LoadReviewAnalyzer {

    const val MIN_RPM = 0.5
    const val MAX_RPM = 12.0

    private val revised = Regex(
        """\b(?:revised|amended|re-?issued|corrected|updated\s+rate)\b|""" +
            """исправлен|обновл[её]н|revisad[oa]|corregid[oa]""",
        RegexOption.IGNORE_CASE,
    )
    private val rateLabel = Regex(
        """rate|total|pay|line\s*haul|linehaul|amount|flat|\$|""" + LoadSynonyms.rate.joinToString("|"),
        RegexOption.IGNORE_CASE,
    )
    private val milesLabel = Regex("""\bmi(?:les?)?\b|distance|millas|миль|км|\bkm\b""", RegexOption.IGNORE_CASE)
    private val idLabel = Regex(
        """load|trip|order|pro\b|po\b|ref|confirmation|#|carga|рейс|груз|viaje""",
        RegexOption.IGNORE_CASE,
    )
    private val digitComma = Regex("""(?<=\d),(?=\d{3})""")

    fun analyze(text: String, draft: LoadDraftFields, today: LocalDate = LocalDate.now()): LoadReview {
        val plain = text.replace(digitComma, "")
        val windows = StopWindowParser.parse(text, today.year)
        val pickup = windows.firstOrNull { it.role == StopWindowParser.Role.PICKUP }
        val delivery = windows.lastOrNull { it.role == StopWindowParser.Role.DELIVERY }
        return LoadReview(
            confidence = confidence(plain, draft, windows),
            flags = flags(text, draft, windows, pickup, delivery),
            broker = BrokerDetector.detect(text),
            pickupWindow = pickup?.toText(),
            deliveryWindow = delivery?.toText(),
        )
    }

    private fun StopWindowParser.StopWindow.toText() = TimeWindowText(date, start?.toString(), end?.toString())

    private fun confidence(
        plain: String,
        draft: LoadDraftFields,
        windows: List<StopWindowParser.StopWindow>,
    ): Map<LoadField, FieldConfidence> = mapOf(
        LoadField.RATE to numberConfidence(plain, draft.parsedRate(), rateLabel),
        LoadField.MILES to numberConfidence(plain, draft.parsedMiles().takeIf { it > 0 }, milesLabel),
        LoadField.TRIP_ID to labeledText(plain, draft.tripId, idLabel),
        LoadField.PICKUP to placeConfidence(plain, draft.pointA),
        LoadField.DELIVERY to placeConfidence(plain, draft.pointB),
        LoadField.DATE to dateConfidence(draft.date, windows),
    )

    private fun numberConfidence(plain: String, value: Double?, label: Regex): FieldConfidence {
        if (value == null) return FieldConfidence.LOW
        val whole = value % 1.0 == 0.0
        val number = if (whole) "${value.toLong()}(?:\\.0+)?" else Regex.escape(LoadDraftFields.formatAmount(value))
        val re = Regex("""(?<![\d.])$number(?![\d])""")
        val lines = plain.lines().filter { re.containsMatchIn(it) }
        return when {
            lines.any { label.containsMatchIn(it) } -> FieldConfidence.HIGH
            lines.isNotEmpty() -> FieldConfidence.MEDIUM
            else -> FieldConfidence.LOW
        }
    }

    private fun labeledText(plain: String, value: String, label: Regex): FieldConfidence {
        if (value.isBlank()) return FieldConfidence.LOW
        val lines = plain.lines().filter { it.contains(value, ignoreCase = true) }
        return when {
            lines.any { label.containsMatchIn(it) } -> FieldConfidence.HIGH
            lines.isNotEmpty() -> FieldConfidence.MEDIUM
            else -> FieldConfidence.LOW
        }
    }

    private fun placeConfidence(plain: String, value: String): FieldConfidence {
        if (value.isBlank()) return FieldConfidence.LOW
        val city = value.substringBefore(',').trim()
        val inText = city.isNotEmpty() && plain.contains(city, ignoreCase = true)
        val place = LoadDraftFields.isPlace(value)
        return when {
            place && inText -> FieldConfidence.HIGH
            place || inText -> FieldConfidence.MEDIUM
            else -> FieldConfidence.LOW
        }
    }

    private fun dateConfidence(date: String, windows: List<StopWindowParser.StopWindow>): FieldConfidence {
        val parsed = runCatching { LocalDate.parse(date) }.getOrNull() ?: return FieldConfidence.LOW
        return if (windows.any { it.date == parsed }) FieldConfidence.HIGH else FieldConfidence.MEDIUM
    }

    private fun flags(
        text: String,
        draft: LoadDraftFields,
        windows: List<StopWindowParser.StopWindow>,
        pickup: StopWindowParser.StopWindow?,
        delivery: StopWindowParser.StopWindow?,
    ): Set<ReviewFlag> = buildSet {
        val rate = draft.parsedRate()
        val miles = draft.parsedMiles()
        if (rate != null && miles > 0) {
            val rpm = rate / miles
            if (rpm < MIN_RPM) add(ReviewFlag.RPM_LOW)
            if (rpm > MAX_RPM) add(ReviewFlag.RPM_HIGH)
        }
        if (revised.containsMatchIn(text)) add(ReviewFlag.REVISED)
        val pickupAt = pickup?.startAt()
        val deliveryAt = delivery?.startAt()
        if (pickupAt != null && deliveryAt != null && pickupAt.isAfter(deliveryAt)) {
            add(ReviewFlag.PICKUP_AFTER_DELIVERY)
        }
        val dated = windows.mapNotNull { it.startAt() }
        if (dated.zipWithNext().any { (a, b) -> b.isBefore(a) }) add(ReviewFlag.STOP_ORDER)
    }
}
