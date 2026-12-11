@file:Suppress("ktlint")

package com.truckerload.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.time.LocalDate
import java.util.zip.ZipInputStream

class XlsxWriterTest {

    @Test
    fun toBytes_writesOpenXmlParts() {
        val sheets = listOf(
            WorkbookSheet(
                "Summary",
                listOf(
                    listOf(WorkbookCell("Label"), WorkbookCell("Value")),
                    listOf(WorkbookCell("A & <B>"), WorkbookCell("12.50", WorkbookCell.TYPE_NUMBER, "Money")),
                    listOf(WorkbookCell("Day"), WorkbookCell("2026-01-01T00:00:00.000", WorkbookCell.TYPE_DATE, "Date")),
                ),
                headerRow = true,
            ),
            WorkbookSheet("Bad:/Name?", emptyList(), headerRow = false),
        )
        val parts = unzip(XlsxWriter.toBytes(sheets))
        assertEquals(
            setOf(
                "[Content_Types].xml", "_rels/.rels", "xl/workbook.xml", "xl/_rels/workbook.xml.rels",
                "xl/styles.xml", "xl/worksheets/sheet1.xml", "xl/worksheets/sheet2.xml",
            ),
            parts.keys,
        )
        val sheet1 = parts.getValue("xl/worksheets/sheet1.xml")
        assertTrue(sheet1.contains("""<c r="A1" t="inlineStr" s="1">"""))
        assertTrue(sheet1.contains("A &amp; &lt;B&gt;"))
        assertTrue(sheet1.contains("""<c r="B2" s="2"><v>12.50</v></c>"""))
        assertTrue(sheet1.contains("""<c r="B3" s="7"><v>46023</v></c>"""))
        assertTrue(parts.getValue("xl/workbook.xml").contains("""name="Bad--Name-""""))
    }

    @Test
    fun columnNameAndSerialDay() {
        assertEquals("A", XlsxWriter.columnName(0))
        assertEquals("Z", XlsxWriter.columnName(25))
        assertEquals("AA", XlsxWriter.columnName(26))
        assertEquals(45658L, XlsxWriter.serialDay(LocalDate.parse("2025-01-01")))
    }

    private fun unzip(bytes: ByteArray): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                out[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
            }
        }
        return out
    }
}
