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
 * Multi-stop rate cons (`Stop 2: Delivery … Stop 3: Delivery`): the load ends at the last delivery
 * stop, not the first one. Returns "City, ST" of the highest-numbered delivery stop when the text
 * has at least two numbered delivery stops; null otherwise.
 */
internal object LastDeliveryFinder {
    private const val WINDOW_LINES = 8
    private val header = Regex("""(?i)^\s*stop\s*#?\s*(\d{1,2})\s*[:\-]?\s*(?:delivery|drop|consignee|receiver|unload)""")
    private val anyStop = Regex("""(?i)^\s*stop\s*#?\s*\d{1,2}\b""")
    private const val CITY_WORD = "[${LatinLetters.UPPER}][${LatinLetters.LETTER}.'\\-]+"
    private val cityState = Regex("\\b($CITY_WORD(?: $CITY_WORD){0,2}),\\s*([A-Z]{2})\\b")

    fun find(text: String): String? {
        val lines = text.lines()
        val deliveries = lines.indices.mapNotNull { i -> header.find(lines[i])?.let { i to it.groupValues[1].toInt() } }
        if (deliveries.size < 2) return null
        val (start, _) = deliveries.maxBy { it.second }
        for (line in lines.subList(start + 1, minOf(lines.size, start + 1 + WINDOW_LINES))) {
            if (anyStop.containsMatchIn(line)) break
            cityState.findAll(line).firstOrNull { it.groupValues[2] in StateCodes.all }
                ?.let { return "${it.groupValues[1]}, ${it.groupValues[2]}" }
        }
        return null
    }
}
