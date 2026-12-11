@file:Suppress("MagicNumber", "ReturnCount")

package com.truckerload.domain.parser

import java.time.LocalDate

/**
 * The date of the LAST delivery stop (`Delivery window: 2026-12-15`, `Consignee … Date: 12/15/2026`,
 * `DEL 12/15`, `2) Dallas, TX Dec 15 07:30`). Section 0: a load counts on its finish / delivery
 * date, so this beats the pickup date whenever the text has it. Mirrored by iOS `DeliveryDateFinder`.
 */
internal object DeliveryDateFinder {
    private const val WINDOW_LINES = 4
    private val anchor = Regex(
        """(?i)\b(?:deliver(?:y|ies|ed)?|consignee|receiver|drop\s*-?\s*off|final\s+stop|stop\s*#?\s*[2-9])\b""" +
            """|^\s*(?:[2-9]\)|DEL\s+\d)""",
    )
    private val pickupAnchor = Regex("""(?i)\b(?:pick\s*-?\s*up|shipper|origin|stop\s*#?\s*1)\b|^\s*(?:1\)|PU\s+\d)""")
    private val instructions = Regex("""(?i)\b(?:instructions?|requirements?|policy|appointment\s+required)\b""")

    /** ISO date of the last delivery stop, or "" when the text names none. */
    fun find(text: String, referenceMillis: Long, today: LocalDate): String {
        val lines = text.lines()
        var last = ""
        lines.forEachIndexed { index, line ->
            val hit = anchor.find(line) ?: return@forEachIndexed
            val bareInstruction = instructions.containsMatchIn(line) && !hasDate(line, referenceMillis, today, text)
            if (bareInstruction) return@forEachIndexed
            val onLine = PickupDateFinder.dateOn(line.substring(hit.range.first), referenceMillis, today, text)
            val found = onLine ?: lines.subList(index + 1, minOf(lines.size, index + 1 + WINDOW_LINES))
                .takeWhile { !(pickupAnchor.containsMatchIn(it) && !anchor.containsMatchIn(it)) }
                .firstNotNullOfOrNull { PickupDateFinder.dateOn(it, referenceMillis, today, text) }
            if (found != null) last = found
        }
        return last
    }

    private fun hasDate(line: String, referenceMillis: Long, today: LocalDate, doc: String): Boolean =
        PickupDateFinder.dateOn(line, referenceMillis, today, doc) != null
}

/**
 * The business date of an imported load (Section 0): the delivery date when the document has one,
 * otherwise the parsed (pickup) date with [Result.pickupOnly] set so the review asks the driver
 * to confirm. A delivery before pickup, or more than [MAX_TRANSIT_DAYS] after it, is ignored.
 */
object LoadBusinessDate {
    data class Result(val date: String, val pickupOnly: Boolean)

    private const val MAX_TRANSIT_DAYS = 30L

    fun resolve(text: String, draftDate: String, referenceMillis: Long, today: LocalDate): Result {
        val delivery = DeliveryDateFinder.find(text, referenceMillis, today).toDateOrNull()
        val pickupText = PickupDateFinder.find(text, referenceMillis, today)
        val pickup = pickupText.toDateOrNull()
        val plausible = delivery != null &&
            (pickup == null || (!delivery.isBefore(pickup) && !delivery.isAfter(pickup.plusDays(MAX_TRANSIT_DAYS))))
        if (plausible) return Result(delivery.toString(), pickupOnly = false)
        val usedPickup = pickupText.isNotBlank() && draftDate.take(10) == pickupText
        return Result(draftDate, pickupOnly = usedPickup)
    }

    private fun String.toDateOrNull(): LocalDate? =
        takeIf { it.length >= 10 }?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }
}
