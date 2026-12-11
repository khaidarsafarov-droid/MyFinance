@file:Suppress(
    "MagicNumber",
    "ReturnCount",
    "MaxLineLength",
    "CyclomaticComplexMethod",
    "NestedBlockDepth",
    "LoopWithTooManyJumpStatements",
)

package com.truckerload.domain.parser

import java.time.LocalDate

/**
 * The date of the first pickup stop (`PICKUP … Date: 12/20/2026`, `Shipper Name: … Date: 03/27/2018`,
 * `PU 09/24/18`, `1) Phoenix, AZ Dec 23 07:30`). A rate con's header carries the issue or agreement
 * date; the load moves on the pickup date, so this one wins when the text has it.
 */
internal object PickupDateFinder {
    private const val WINDOW_LINES = 4
    private val anchor = Regex(
        """(?i)\b(?:pick\s*-?\s*up|shipper|origin|stop\s*#?\s*1)\b|^\s*(?:1\)|PU\s+\d)""",
    )
    private val stopEnd = Regex("""(?i)\b(?:delivery|deliver|consignee|drop|receiver|stop\s*#?\s*2)\b|^\s*2\)""")

    /** ISO date or "" when no pickup section with an explicit date is found. */
    fun find(text: String, referenceMillis: Long, today: LocalDate): String {
        val lines = text.lines()
        lines.forEachIndexed { index, line ->
            val hit = anchor.find(line) ?: return@forEachIndexed
            dateOn(line.substring(hit.range.first), referenceMillis, today, text)?.let { return it }
            for (next in lines.subList(index + 1, minOf(lines.size, index + 1 + WINDOW_LINES))) {
                if (stopEnd.containsMatchIn(next) && !anchor.containsMatchIn(next)) break
                dateOn(next, referenceMillis, today, text)?.let { return it }
            }
        }
        return ""
    }

    private val isoDay = Regex("""(?<!\d)(20\d{2})-(\d{2})-(\d{2})(?!\d)""")

    /** An ISO day (`Delivery window: 2026-12-03 06:00`) first, then explicit dates. Same order as iOS. */
    internal fun dateOn(line: String, referenceMillis: Long, today: LocalDate, doc: String): String? {
        isoDay.find(line)?.let { match ->
            val (y, m, d) = match.destructured
            runCatching { LocalDate.of(y.toInt(), m.toInt(), d.toInt()) }.getOrNull()?.let { return it.toString() }
        }
        val year = today.year
        ParseUtils.normalizeTextMonthDate(line, year).takeIf { it.isNotBlank() }?.let { return it }
        MultilingualDate.extract(line, today, doc, explicitOnly = true)?.let { return it.toString() }
        return ParseUtils.normalizeTextMonthDate(line, year, referenceMillis).takeIf { it.isNotBlank() }
    }
}
