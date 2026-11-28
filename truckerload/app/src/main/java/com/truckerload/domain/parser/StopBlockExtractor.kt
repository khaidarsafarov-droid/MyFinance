package com.truckerload.domain.parser

import java.time.LocalDate

/**
 * Reads broker documents laid out as one block per stop (`SHIPPER #1:` / `RECEIVER #2:`, `Shipper :1` /
 * `Consignee # 1`, `Shipper Name:` / `Consignee Name:`, `PU 1 Name:` / `SO 2 Name:`, `PU 09/24/18 |` table rows)
 * and takes the city of each block from its `City, ST 12345` line. Addresses outside a stop block (broker,
 * carrier, billing) are never used. The pickup is the first shipper block; the delivery is the receiver block
 * with the latest date (the last one when dates are missing).
 */
internal object StopBlockExtractor {

    data class Stops(val pickup: String?, val delivery: String?)

    private val pickupHeader = Regex(
        """^\s*(?:SHIPPER\s*#?\s*:?\s*\d+\s*:?|Shipper\s+Name\s*:|PU\s*\d+\s+Name\s*:|PU\s+\d{1,2}/\d{1,2}/\d{2,4})""",
        RegexOption.IGNORE_CASE,
    )
    private val deliveryHeader = Regex(
        """^\s*(?:RECEIVER\s*#?\s*\d+\s*:|CONSIGNEE\s*#?\s*:?\s*\d+|Consignee\s+Name\s*:|""" +
            """S[O0]\s*\d+\s+Name\s*:|(?:SO|S[O0I1]\S{0,2}|DEL|DO)\s+\d{1,2}/\d{1,2}/\d{2,4})""",
        RegexOption.IGNORE_CASE,
    )
    private val sectionEnd = Regex(
        """^\s*(?:Rate Details|Payment|Total\b|Notes\b|Driving Directions|Instructions|Detention)""",
        RegexOption.IGNORE_CASE,
    )
    private const val CITY_WORD = "[${LatinLetters.LETTER}][${LatinLetters.LETTER}.']*"
    private const val CITY = """($CITY_WORD(?: $CITY_WORD){0,2})"""
    private const val LEAD = """(?:^|\s{2,}|[|:]\s*|\d\s)"""
    private val withComma = Regex("""$LEAD$CITY\s*,\s*([A-Za-z]{2}|[A-Za-z]+(?: [A-Za-z]+)?)\s+\d{5}(?:-\d{4})?\b""")
    private val noComma = Regex("""$LEAD$CITY\s+([A-Z]{2})\s+\d{5}(?:-\d{4})?\b""")

    /** Overlapping PDF columns can glue the state onto the city: `SOUTH PLAINFIELNJ 07080`. */
    private val glued = Regex("""$LEAD([A-Z][A-Z.']*(?: [A-Z][A-Z.']*){0,2}?)([A-Z]{2})\s+\d{5}(?:-\d{4})?\b""")
    private val slashDate = Regex("""\b(\d{1,2})/(\d{1,2})/(\d{2}|\d{4})\b""")
    private val isoDate = Regex("""\b\d{4}-\d{2}-\d{2}\b""")
    private const val MAX_BLOCK_LINES = 12

    private data class Block(val pickup: Boolean, val lines: List<String>)

    fun extract(text: String): Stops? {
        val blocks = blocks(text.lines())
        if (blocks.none { it.pickup } || blocks.none { !it.pickup }) return null
        val pickup = blocks.filter { it.pickup }.firstNotNullOfOrNull { cityOf(it) }
        val deliveries = blocks.filterNot { it.pickup }.mapNotNull { b -> cityOf(b)?.let { it to dateOf(b) } }
        val dated = deliveries.all { it.second != null }
        val delivery = if (dated) deliveries.maxByOrNull { it.second!! }?.first else deliveries.lastOrNull()?.first
        return Stops(pickup, delivery).takeIf { pickup != null || delivery != null }
    }

    private fun blocks(lines: List<String>): List<Block> {
        val out = mutableListOf<Block>()
        var current: MutableList<String>? = null
        var currentPickup = false
        fun close() {
            current?.let { out += Block(currentPickup, it.toList()) }
            current = null
        }
        for (line in lines) {
            val isPickup = pickupHeader.containsMatchIn(line)
            val isDelivery = !isPickup && deliveryHeader.containsMatchIn(line)
            when {
                isPickup || isDelivery -> {
                    close()
                    current = mutableListOf(line)
                    currentPickup = isPickup
                }

                sectionEnd.containsMatchIn(line) -> close()

                current != null -> current!!.add(line)
            }
            if ((current?.size ?: 0) >= MAX_BLOCK_LINES) close()
        }
        close()
        return out
    }

    private fun cityOf(block: Block): String? = block.lines.firstNotNullOfOrNull { line ->
        val m = withComma.find(line) ?: noComma.find(line) ?: glued.find(line) ?: return@firstNotNullOfOrNull null
        val state = stateCode(m.groupValues[2]) ?: return@firstNotNullOfOrNull null
        "${m.groupValues[1].trim()}, $state"
    }

    private fun stateCode(raw: String): String? {
        val upper = raw.trim().uppercase()
        return if (upper.length == 2) upper.takeIf { it in StateCodes.all } else StateCodes.byName[upper]
    }

    private fun dateOf(block: Block): LocalDate? = block.lines.firstNotNullOfOrNull { line ->
        isoDate.find(line)?.let { runCatching { LocalDate.parse(it.value) }.getOrNull() }
            ?: slashDate.find(line)?.let { m ->
                val (month, day, year) = m.destructured
                val y = year.toInt().let { if (it < CENTURY) CURRENT_CENTURY + it else it }
                runCatching { LocalDate.of(y, month.toInt(), day.toInt()) }.getOrNull()
            }
    }

    private const val CENTURY = 100
    private const val CURRENT_CENTURY = 2000
}
