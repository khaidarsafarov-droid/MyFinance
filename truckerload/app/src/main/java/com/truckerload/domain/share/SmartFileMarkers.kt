@file:Suppress("MaxLineLength")

package com.truckerload.domain.share

import java.util.Locale

/**
 * Multilingual clues used by [SmartFileClassifier]. Header and filename are
 * scored separately from the body so a settlement that lists trips cannot
 * look like a single load.
 */
internal object SmartFileMarkers {

    fun haystack(text: String, fileName: String?): String = listOfNotNull(fileName?.replace('-', ' ')?.replace('_', ' '), text)
        .joinToString("\n")
        .replace("\r\n", "\n")

    fun headerOf(text: String, lines: Int = HEADER_LINES): String = text.replace("\r\n", "\n").lineSequence().take(lines).joinToString("\n")

    fun hits(source: String, patterns: List<Regex>): Int = patterns.count { it.containsMatchIn(source) }

    fun any(source: String, patterns: List<Regex>): Boolean = patterns.any { it.containsMatchIn(source) }

    fun settlement(source: String): Boolean = any(source, SETTLEMENT)

    fun settlementHeaderOrName(header: String, fileName: String?): Boolean {
        val name = fileName.orEmpty().replace('-', ' ').replace('_', ' ')
        return settlement(header) || settlement(name)
    }

    fun load(source: String): Int = hits(source, LOAD)

    fun paycheck(source: String): Int = hits(source, PAYCHECK)

    fun diesel(source: String): Int = hits(source, DIESEL)

    fun def(source: String): Int = hits(source, DEF)

    fun maintenance(source: String): Int = hits(source, MAINTENANCE)

    fun expenses(source: String): Int = hits(source, EXPENSES)

    fun pod(source: String): Boolean = any(source, POD)

    fun rateOrLinehaul(source: String): Boolean = any(source, RATE_OR_LINEHAUL)

    fun dieselAmount(source: String): Boolean = any(source, DIESEL_AMOUNT)

    fun defAmount(source: String): Boolean = any(source, DEF_AMOUNT)

    fun looksLikeDieselSheet(text: String, fileName: String?): Boolean {
        val hay = haystack(text, fileName).lowercase(Locale.US)
        val fuel = DIESEL_SHEET_TOKENS.any { it in hay }
        val columns = DIESEL_SHEET_COLUMNS.count { it in hay }
        return fuel && columns >= 2
    }

    private const val HEADER_LINES = 14

    private val SETTLEMENT = listOf(
        regex("""net\s*pay|driver\s*sett+e?ment|pay\s*period|gross\s*pay|deductions?"""),
        regex("""\bytd\b|year[\s-]*to[\s-]*date|pay\s*stub|paycheck|pay\s*statement"""),
        regex("""settlement\s*(?:total|summary|date|period)|weekly\s*sett+e?ment"""),
        regex("""зарплат|расч[её]тн|к\s*выплате|на\s*руки|удержан"""),
        regex("""liquidaci[oó]n|pago\s*neto|periodo\s*de\s*pago|n[oó]mina"""),
        regex("""r[eè]glement|salaire\s*net|bulletin\s*de\s*paie|p[eé]riode\s*de\s*paie"""),
    )

    private val PAYCHECK = SETTLEMENT + listOf(
        regex("""take[\s-]*home|driver\s*pay|owner\s*operator\s*sett+e?ment"""),
        regex("""compensation\s*summary|driver\s*statement"""),
    )

    private val LOAD = listOf(
        regex("""rate[\s\-]*confirmation|load[\s\-]*confirmation|load[\s\-]*tender|\brate\s*con\b"""),
        regex("""trip[\s\-_]*id|load\s*(?:#|number|no\b|id\b)|номер\s+груза"""),
        regex("""total[\s\-_]*rate|line[\s\-_]*haul|estimated[\s\-_]*rate|carrier\s*rate"""),
        regex("""pu[\s\-]*address|del[\s\-]*address|pickup|delivery|погрузк|разгрузк"""),
        regex("""подтверждени[ея]\s+ставк|confirmaci[oó]n\s+de\s+tarifa|confirmation\s+de\s+tarif"""),
        regex("""n[uú]mero\s+de\s+carga|num[eé]ro\s+de\s+chargement|recogida|entrega|ramassage|livraison"""),
    )

    private val DIESEL = listOf(
        regex("""\bdiesel\b|\bдизел|\bulsd\b|#2\s*diesel|gas[oó]leo|gazole"""),
        regex("""fuel\s*receipt|pump\s*total|gallons?|\bgal\b|топлив|combustible|carburant"""),
        regex("""pilot|love'?s|flying\s*j|ta\s*petro"""),
    )

    private val DEF = listOf(
        regex("""diesel\s*exhaust\s*fluid|мочевин|\bad[\s\-]?blue\b|\bbluedef\b"""),
        regex("""\bDEF\b|def\s*fill|def\s*gal"""),
    )

    private val MAINTENANCE = listOf(
        regex("""oil\s*change|preventive\s*maintenance|pm\s*service|shop\s*invoice|work\s*order"""),
        regex("""техобслуж|замена\s*масла|cambio\s*de\s*aceite|vidange|facture\s*d['’]entretien"""),
        regex("""lube\s*service|pm\s*inspection|factura\s*de\s*taller"""),
    )

    private val EXPENSES = listOf(
        regex("""\blumper\b|\btoll\b|\bscale\s*(?:ticket|receipt)?\b|cat\s*scale"""),
        regex("""parking|wash|мойк|парковк|peaje|b[aá]scula|lavado|p[eé]age|lavage"""),
        regex("""receipt|чек|recibo|re[cç]u"""),
    )

    private val POD = listOf(
        regex("""proof\s*of\s*delivery|\bPOD\b|bill\s*of\s*lading|\bBOL\b"""),
        regex("""signed\s*(?:by|delivery)|consignee\s*signature|доказательств[оа]\s*доставк"""),
        regex("""prueba\s*de\s*entrega|conocimiento\s*de\s*embarque|preuve\s*de\s*livraison"""),
    )

    private val RATE_OR_LINEHAUL = listOf(
        regex("""total\s*rate|line[\s\-]*haul|estimated\s*rate|carrier\s*rate|agreed\s*rate"""),
        regex("""(?:^|\n)\s*rate\s*:?\s*\$?\s*\d"""),
        regex("""ставка\s*:?\s*\$?\s*\d|tarifa\s*:?\s*\$?\s*\d|tarif\s*:?\s*\$?\s*\d"""),
    )

    private val DIESEL_AMOUNT = listOf(
        regex("""(?:diesel|ulsd|#2\s*diesel).{0,40}\d"""),
        regex("""\d+(?:\.\d+)?\s*(?:gal|gallons).{0,24}diesel"""),
        regex("""diesel.{0,24}\d+(?:\.\d+)?\s*(?:gal|gallons|\$)"""),
    )

    private val DEF_AMOUNT = listOf(
        regex("""(?:\bDEF\b|ad[\s\-]?blue|diesel\s*exhaust).{0,40}\d"""),
        regex("""\d+(?:\.\d+)?\s*(?:gal|gallons).{0,24}(?:\bDEF\b|ad[\s\-]?blue)"""),
    )

    private val DIESEL_SHEET_TOKENS = listOf("diesel", "fuel", "ulsd", "дизел", "gallons", "gal")
    private val DIESEL_SHEET_COLUMNS = listOf("date", "gallons", "qty", "amount", "location", "дата")

    private fun regex(pattern: String): Regex = Regex(pattern, RegexOption.IGNORE_CASE)
}
