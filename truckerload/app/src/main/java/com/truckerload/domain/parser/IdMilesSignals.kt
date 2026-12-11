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
 * Load id and loaded miles that the layered parsers missed: `Груз №35978246`, `Рейс 55437576`,
 * `Yuk 72273303`, `Order: 98204869`, an id column under an `Order #` / `Load#` table header,
 * `Милі: 1006`, `Mil: 1405`, `Loaded miles: 681` (not the total with deadhead), and a fuel surcharge
 * billed per mile. OCR words that mix Cyrillic look-alikes into Latin (`Lоаd`, `Мilеs`) are folded first.
 */
internal object IdMilesSignals {
    private const val MIN_MILES = 20.0
    private const val MAX_MILES = 5_000.0
    private const val ID = """([A-Z0-9][A-Z0-9\-]{4,19})"""
    private val labeledId = Regex(
        """(?imu)^[\t ]*(?:груз|рейс|заказ|yuk|reys|carga|viaje|load|order|trip)[\t ]*(?:№|#|no\.?|id|number)?[\t ]*[:\-]?[\t ]*$ID\b""",
    )
    private val idHeader = Regex("""(?iu)^(?:order|load|trip)\s*(?:#|no\.?|id|number)$""")
    private val loadedMiles = Regex("""(?iu)\bloaded\s+miles?\s*[:\-]?\s*(\d[\d,]*(?:\.\d+)?)""")
    private val labeledMiles = Regex(
        """(?imu)(?<![\p{L}])(?:miles?|millas|mil|мили|милі|миль|mi)[\t ]*[:\-][\t ]*(\d[\d,]*(?:\.\d+)?)""",
    )

    /** "MI-59", "mi - 59" or "MI–59" is a Michigan highway, not 59 miles. */
    private val michiganHighway = Regex("""^mi[\t ]*[-–—]""", RegexOption.IGNORE_CASE)

    private val fscPerMile = Regex("""(?iu)fuel\s*surcharge\s*\|\s*(\d[\d,]*)\s*\|\s*miles?\b""")

    private val homoglyphs = mapOf(
        'а' to 'a', 'е' to 'e', 'о' to 'o', 'р' to 'p', 'с' to 'c', 'у' to 'y', 'х' to 'x', 'і' to 'i',
        'А' to 'A', 'В' to 'B', 'Е' to 'E', 'К' to 'K', 'М' to 'M', 'Н' to 'H', 'О' to 'O', 'Р' to 'P',
        'С' to 'C', 'Т' to 'T', 'Х' to 'X', 'І' to 'I',
    )
    private val word = Regex("""[\p{L}]+""")

    /** Folds Cyrillic look-alikes to Latin only inside words that already contain Latin letters. */
    fun foldMixedScript(text: String): String = word.replace(text) { m ->
        val w = m.value
        if (w.any { it in 'A'..'Z' || it in 'a'..'z' } && w.any { it in homoglyphs }) {
            w.map { homoglyphs[it] ?: it }.joinToString("")
        } else {
            w
        }
    }

    fun loadId(raw: String): String? {
        val text = foldMixedScript(raw)
        labeledId.findAll(text).map { it.groupValues[1].uppercase() }.firstOrNull { id -> id.count(Char::isDigit) >= 4 }
            ?.let { return it }
        return idUnderHeader(text)
    }

    /** `Order # Total Weight …` then `17944390 44000.00 …`: the token in the id column of the next row. */
    private fun idUnderHeader(text: String): String? {
        val lines = text.lines()
        for (i in 0 until lines.size - 1) {
            val tokens = lines[i].trim().split(Regex("""\s+"""))
            val merged = tokens.mapIndexed { j, t -> if (tokens.getOrNull(j + 1) == "#") "$t #" else t }.filter { it != "#" }
            val column = merged.indexOfFirst { idHeader.matches(it) }.takeIf { it >= 0 } ?: continue
            val value = lines[i + 1].trim().split(Regex("""\s+""")).getOrNull(column) ?: continue
            if (value.length in 5..20 && value.all(Char::isDigit)) return value
        }
        return null
    }

    /** Loaded miles stated by a label; [preferLoaded] is true when the text names loaded miles explicitly. */
    fun miles(raw: String): Pair<Double, Boolean>? {
        val text = foldMixedScript(raw)
        loadedMiles.find(text)?.let { m -> parse(m.groupValues[1])?.let { return it to true } }
        labeledMiles.findAll(text).firstNotNullOfOrNull { match ->
            if (michiganHighway.containsMatchIn(match.value)) null else parse(match.groupValues[1])
        }?.let { return it to false }
        return fscPerMile.find(text)?.let { parse(it.groupValues[1]) }?.let { it to false }
    }

    private fun parse(value: String): Double? = value.replace(",", "").toDoubleOrNull()?.takeIf { it in MIN_MILES..MAX_MILES }
}
