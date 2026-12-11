@file:Suppress("MaxLineLength")

package com.truckerload.utils

import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Minimal Office Open XML (.xlsx) writer: no dependencies, inline strings, fixed styles.
 * Numbers keep a dot decimal; dates become Excel serial days with a yyyy-mm-dd format.
 */
object XlsxWriter {

    const val MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

    private const val MAX_SHEET_NAME = 31
    private const val ALPHABET = 26
    private val EXCEL_EPOCH: LocalDate = LocalDate.parse("1899-12-30")
    private val INVALID_XML = Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F]")
    private val INVALID_SHEET_CHARS = Regex("""[\\/*?:\[\]]""")

    private const val NS_MAIN = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    private const val NS_REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private const val NS_PKG_REL = "http://schemas.openxmlformats.org/package/2006/relationships"
    private const val CT = "application/vnd.openxmlformats-officedocument.spreadsheetml"

    /** Style index per [WorkbookCell.styleId]; matches `cellXfs` in [STYLES]. */
    @Suppress("MagicNumber") // cellXfs positions in STYLES.
    private val STYLE_INDEX = mapOf(
        "Header" to 1,
        "Money" to 2,
        "Miles" to 3,
        "Decimal2" to 4,
        "PricePerGallon" to 5,
        "Integer" to 6,
        "Date" to 7,
    )

    fun toBytes(sheets: List<WorkbookSheet>): ByteArray {
        val names = uniqueNames(sheets.map { it.name })
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            zip.put("[Content_Types].xml", contentTypes(sheets.size))
            zip.put("_rels/.rels", rootRels())
            zip.put("xl/workbook.xml", workbook(names))
            zip.put("xl/_rels/workbook.xml.rels", workbookRels(sheets.size))
            zip.put("xl/styles.xml", STYLES)
            sheets.forEachIndexed { i, sheet -> zip.put("xl/worksheets/sheet${i + 1}.xml", worksheet(sheet)) }
        }
        return bytes.toByteArray()
    }

    /** A1-style column letters: 0 → A, 25 → Z, 26 → AA. */
    fun columnName(index: Int): String {
        var n = index + 1
        val sb = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % ALPHABET
            sb.append('A' + rem)
            n = (n - 1) / ALPHABET
        }
        return sb.reverse().toString()
    }

    /** Excel serial day (1900 date system) for an ISO date. */
    fun serialDay(date: LocalDate): Long = ChronoUnit.DAYS.between(EXCEL_EPOCH, date)

    fun escape(value: String): String = value.replace(INVALID_XML, "")
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    private fun ZipOutputStream.put(name: String, text: String) {
        putNextEntry(ZipEntry(name))
        write(text.toByteArray(Charsets.UTF_8))
        closeEntry()
    }

    private fun uniqueNames(raw: List<String>): List<String> {
        val used = HashSet<String>()
        return raw.mapIndexed { i, name ->
            val base = name.replace(INVALID_SHEET_CHARS, "-").trim().ifEmpty { "Sheet${i + 1}" }.take(MAX_SHEET_NAME)
            var candidate = base
            var n = 2
            while (!used.add(candidate.lowercase())) {
                val suffix = " ($n)"
                candidate = base.take(MAX_SHEET_NAME - suffix.length) + suffix
                n++
            }
            candidate
        }
    }

    private fun contentTypes(count: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        append("""<Default Extension="xml" ContentType="application/xml"/>""")
        append("""<Override PartName="/xl/workbook.xml" ContentType="$CT.sheet.main+xml"/>""")
        append("""<Override PartName="/xl/styles.xml" ContentType="$CT.styles+xml"/>""")
        for (i in 1..count) {
            append("""<Override PartName="/xl/worksheets/sheet$i.xml" ContentType="$CT.worksheet+xml"/>""")
        }
        append("</Types>")
    }

    private fun rootRels(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
        """<Relationships xmlns="$NS_PKG_REL">""" +
        """<Relationship Id="rId1" Type="$NS_REL/officeDocument" Target="xl/workbook.xml"/>""" +
        "</Relationships>"

    private fun workbook(names: List<String>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<workbook xmlns="$NS_MAIN" xmlns:r="$NS_REL"><sheets>""")
        names.forEachIndexed { i, name ->
            append("""<sheet name="${escape(name)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>""")
        }
        append("</sheets></workbook>")
    }

    private fun workbookRels(count: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Relationships xmlns="$NS_PKG_REL">""")
        for (i in 1..count) {
            append("""<Relationship Id="rId$i" Type="$NS_REL/worksheet" Target="worksheets/sheet$i.xml"/>""")
        }
        append("""<Relationship Id="rId${count + 1}" Type="$NS_REL/styles" Target="styles.xml"/>""")
        append("</Relationships>")
    }

    private fun worksheet(sheet: WorkbookSheet): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<worksheet xmlns="$NS_MAIN"><sheetData>""")
        sheet.rows.forEachIndexed { r, row ->
            val rowNum = r + 1
            append("""<row r="$rowNum">""")
            row.forEachIndexed { c, cell ->
                val header = sheet.headerRow && r == 0
                appendCell(this, "${columnName(c)}$rowNum", cell, header)
            }
            append("</row>")
        }
        append("</sheetData></worksheet>")
    }

    private fun appendCell(sb: StringBuilder, ref: String, cell: WorkbookCell, header: Boolean) {
        val styleIndex = if (header) STYLE_INDEX.getValue("Header") else cell.styleId?.let { STYLE_INDEX[it] } ?: 0
        val s = if (styleIndex == 0) "" else """ s="$styleIndex""""
        when (cell.type) {
            WorkbookCell.TYPE_NUMBER -> sb.append("""<c r="$ref"$s><v>${escape(cell.value)}</v></c>""")

            WorkbookCell.TYPE_DATE -> {
                val day = runCatching { LocalDate.parse(cell.value.take(ISO_DATE_LENGTH)) }.getOrNull()
                if (day == null) {
                    sb.append("""<c r="$ref" t="inlineStr"$s><is><t>${escape(cell.value)}</t></is></c>""")
                } else {
                    sb.append("""<c r="$ref"$s><v>${serialDay(day)}</v></c>""")
                }
            }

            else -> if (cell.value.isNotEmpty() || header) {
                sb.append("""<c r="$ref" t="inlineStr"$s><is><t xml:space="preserve">${escape(cell.value)}</t></is></c>""")
            }
        }
    }

    private const val ISO_DATE_LENGTH = 10

    private const val STYLES = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
        """<styleSheet xmlns="$NS_MAIN">""" +
        """<numFmts count="2"><numFmt numFmtId="164" formatCode="0.000"/>""" +
        """<numFmt numFmtId="165" formatCode="yyyy\-mm\-dd"/></numFmts>""" +
        """<fonts count="2"><font><sz val="11"/><name val="Calibri"/></font>""" +
        """<font><b/><sz val="11"/><name val="Calibri"/></font></fonts>""" +
        """<fills count="3"><fill><patternFill patternType="none"/></fill>""" +
        """<fill><patternFill patternType="gray125"/></fill>""" +
        """<fill><patternFill patternType="solid"><fgColor rgb="FFE6EDE9"/><bgColor indexed="64"/></patternFill></fill>""" +
        """</fills><borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>""" +
        """<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>""" +
        """<cellXfs count="8">""" +
        """<xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>""" +
        """<xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/>""" +
        """<xf numFmtId="4" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>""" +
        """<xf numFmtId="1" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>""" +
        """<xf numFmtId="2" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>""" +
        """<xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>""" +
        """<xf numFmtId="1" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>""" +
        """<xf numFmtId="165" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>""" +
        """</cellXfs><cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles>""" +
        "</styleSheet>"
}
