package com.truckerload.domain.parser

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Pickup/delivery appointment windows, one per stop block, in document order. */
internal object StopWindowParser {

    enum class Role { PICKUP, DELIVERY }

    data class StopWindow(val role: Role, val date: LocalDate?, val start: LocalTime?, val end: LocalTime?) {
        fun startAt(): LocalDateTime? = date?.atTime(start ?: LocalTime.MIDNIGHT)
    }

    /** Headers start a line; right-column labels far out ("      Delivery Time:") are not stop headers. */
    private const val LEAD = """^[ \t]{0,6}[\p{So}\d#.:)\-\s]{0,6}"""
    private val pickupHeader = Regex(
        LEAD + """(?:shipper|pick[\s-]?ups?\b|pickup|pu\b|origin|loaded\b|carga|recoge|загрузка|пикап|yuklash|""" +
            """stop\s*\d+\s*[:\-–—]?\s*pick)""",
        setOf(RegexOption.IGNORE_CASE),
    )
    private val deliveryHeader = Regex(
        LEAD + """(?:receiver|consignee|deliver(?:y|ies)?\b|drop\b|so\s*\d|del\b|destination|empty\b|descarga|""" +
            """S[O0I1]\S{0,2}\s+\d{1,2}/\d{1,2}|""" +
            """entrega|выгрузка|tushirish|stop\s*\d+\s*[:\-–—]?\s*(?:drop|deliv))""",
        setOf(RegexOption.IGNORE_CASE),
    )
    private val monthNames = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private val isoDate = Regex("""\b(\d{4})-(\d{2})-(\d{2})(?!\d)""")
    private val slashDate = Regex("""\b(\d{1,2})/(\d{1,2})(?:/(\d{2}|\d{4}))?\b""")
    private val dotDate = Regex("""\b(\d{1,2})\.(\d{1,2})\.(\d{4})\b""")

    /** Labels anywhere in a line, for one-line posts and chats ("PU Dallas 12/04 09:30 · Deliver 12/05 14:00"). */
    private val inlineLabel = Regex(
        """(?<![\p{L}])(?:(pick[\s-]?ups?|pickup|pu|origin|загрузка|забор|пикап|carga|recoge|yuklash)|""" +
            """(deliver(?:y|ies)?|drop(?:-off)?|del|destination|доставка|выгрузка|descarga|entrega|tushirish))""" +
            """(?![\p{L}])""",
        RegexOption.IGNORE_CASE,
    )
    private const val INLINE_SPAN = 160

    private val namedDate = Regex(
        """\b(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\.?\s+(\d{1,2})(?:,?\s+(\d{4}))?\b""",
        RegexOption.IGNORE_CASE,
    )
    private const val TIME = """(\d{1,2}):(\d{2})(?:\s*([ap])\.?m\b\.?)?"""
    private val range = Regex(
        """(?<!\d)$TIME\s*(?:-|–|—|\bto\b|\bдо\b|\ba\b|\bhasta\b)\s*(?:\d{4}-\d{2}-\d{2}\s+)?$TIME""",
        RegexOption.IGNORE_CASE,
    )
    private val clock = Regex("""(?<!\d)$TIME""", RegexOption.IGNORE_CASE)

    /** `07/27/2022 1100`: a 24-hour time written without a colon right after a date. */
    private val military = Regex("""\d{1,2}/\d{1,2}/\d{2,4}\s+([01]\d|2[0-3])([0-5]\d)\b""")
    private const val SEGMENT_LINES = 7
    private const val CENTURY = 100
    private const val CURRENT_CENTURY = 2000
    private const val MONTHS = 12
    private const val NOON = 12

    fun parse(text: String, referenceYear: Int): List<StopWindow> {
        val byLine = byHeaderLines(text, referenceYear)
        if (byLine.any { it.role == Role.PICKUP } && byLine.any { it.role == Role.DELIVERY }) return byLine
        val inline = inline(text, referenceYear)
        return if (inline.size > byLine.size) inline else byLine
    }

    private fun inline(text: String, year: Int): List<StopWindow> {
        val labels = inlineLabel.findAll(text).toList()
        return labels.mapIndexedNotNull { i, m ->
            val end = minOf(labels.getOrNull(i + 1)?.range?.first ?: text.length, m.range.first + INLINE_SPAN)
            val role = if (m.groupValues[1].isNotEmpty()) Role.PICKUP else Role.DELIVERY
            windowOf(role, listOf(text.substring(m.range.first, end)), year)
        }
    }

    private fun byHeaderLines(text: String, referenceYear: Int): List<StopWindow> {
        val out = mutableListOf<StopWindow>()
        val lines = text.lines()
        var i = 0
        while (i < lines.size) {
            val role = roleOf(lines[i])
            if (role == null) {
                i++
                continue
            }
            val segment = mutableListOf(lines[i])
            var j = i + 1
            while (j < lines.size && segment.size < SEGMENT_LINES && roleOf(lines[j]) == null) segment += lines[j++]
            windowOf(role, segment, referenceYear)?.let { out += it }
            i = j
        }
        return out
    }

    private fun roleOf(line: String): Role? = when {
        pickupHeader.containsMatchIn(line) -> Role.PICKUP
        deliveryHeader.containsMatchIn(line) -> Role.DELIVERY
        else -> null
    }

    private fun windowOf(role: Role, segment: List<String>, year: Int): StopWindow? {
        val text = segment.joinToString("\n")
        val date = dateIn(text, year)
        val r = range.find(text)?.destructured
        val start = r?.let { (h, m, p) -> time(h, m, p) }
            ?: clock.find(text)?.destructured?.let { (h, m, p) -> time(h, m, p) }
            ?: military.find(text)?.destructured?.let { (h, m) -> time(h, m, "") }
        val end = r?.let { time(it.component4(), it.component5(), it.component6()) }
        return if (date == null && start == null) null else StopWindow(role, date, start, end)
    }

    private fun time(h: String, m: String, amPm: String): LocalTime? {
        val hour = h.toInt()
        val hour24 = when {
            amPm.equals("p", ignoreCase = true) && hour < NOON -> hour + NOON
            amPm.equals("a", ignoreCase = true) && hour == NOON -> 0
            else -> hour
        }
        return runCatching { LocalTime.of(hour24, m.toInt()) }.getOrNull()
    }

    private fun dateIn(text: String, year: Int): LocalDate? =
        isoDate.find(text)?.let { runCatching { LocalDate.parse(it.value) }.getOrNull() }
            ?: slashDate.find(text)?.destructured?.let { (a, b, y) ->
                val fullYear = y.toIntOrNull()?.let { if (it < CENTURY) CURRENT_CENTURY + it else it } ?: year
                val (month, day) = if (a.toInt() > MONTHS) b.toInt() to a.toInt() else a.toInt() to b.toInt()
                runCatching { LocalDate.of(fullYear, month, day) }.getOrNull()
            }
            ?: dotDate.find(text)?.destructured?.let { (day, month, y) ->
                runCatching { LocalDate.of(y.toInt(), month.toInt(), day.toInt()) }.getOrNull()
            }
            ?: namedDate.find(text)?.destructured?.let { (name, day, y) ->
                val month = monthNames.indexOf(name.lowercase()) + 1
                runCatching { LocalDate.of(y.toIntOrNull() ?: year, month, day.toInt()) }.getOrNull()
            }
}
