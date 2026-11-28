package com.truckerload.domain.parser

import com.truckerload.domain.importing.DieselSpreadsheetParser
import com.truckerload.domain.importing.MinimalXlsxBuilder
import com.truckerload.domain.importing.XlsxWorkbookReader
import com.truckerload.domain.ingest.DocumentBytesDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Gemini parser quick wins: all Canadian provinces, diesel sheet choice, BOM/cp1251 text, CAD/C$/€ amounts. */
class ParserQuickWinsTest {

    @Test
    fun stateCodes_includeEveryCanadianProvinceAndTerritory() {
        listOf("ON", "QC", "BC", "AB", "MB", "NS", "NB", "SK", "PE", "NL", "YT", "NT", "NU").forEach {
            assertTrue(it, it in StateCodes.all)
        }
    }

    @Test
    fun rateCon_readsPrairieAndAtlanticStops() {
        val fields = RateConTextExtractor.extract(
            "Shipper\nAcme Grain\nRegina, SK S4P 3Y2\nConsignee\nHarbour Foods\nSt. John's, NL A1C 5M2\nTotal Rate: $3,400.00",
        )
        assertEquals("Regina, SK", fields.pickup)
        assertEquals("St. John's, NL", fields.delivery)
    }

    @Test
    fun decimalInput_acceptsCanadianAndEuroAmounts() {
        assertEquals(2450.5, DecimalInput.parse("CAD 2,450.50")!!, 1e-9)
        assertEquals(1800.0, DecimalInput.parse("C$ 1,800")!!, 1e-9)
        assertEquals(1200.0, DecimalInput.parse("CA$1,200.00")!!, 1e-9)
        assertEquals(950.0, DecimalInput.parse("€950")!!, 1e-9)
        assertEquals(1500.0, DecimalInput.parse("$1,500")!!, 1e-9)
    }

    @Test
    fun rateCon_readsCadAmounts() {
        assertEquals(2400.0, RateConTextExtractor.extract("Total Rate: CAD 2,400.00").rate!!, 1e-9)
        assertEquals(1950.0, RateConTextExtractor.extract("Line haul CAD 1,950").rate!!, 1e-9)
    }

    @Test
    fun decodeText_stripsBomAndReadsWindows1251() {
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "Date,Rate\n".toByteArray(Charsets.UTF_8)
        assertEquals("Date,Rate\n", DocumentBytesDecoder.decodeText(bom))
        val russian = "Дата,Ставка,Город\n01.03.2026,1500,Чикаго\n"
        val cp1251 = russian.toByteArray(charset("windows-1251"))
        assertEquals(russian, DocumentBytesDecoder.decodeText(cp1251))
    }

    @Test
    fun telegramImportPaths_decodeThroughDocumentBytesDecoder() {
        listOf(
            "com/truckerload/sync/telegram/TelegramMessageParser.kt",
            "com/truckerload/sync/telegram/TelegramDocumentUpdateHandler.kt",
            "com/truckerload/sync/import/ImportDocumentHandler.kt",
        ).forEach { path ->
            val source = readMainSource(path)
            assertTrue(path, source.contains("DocumentBytesDecoder.decodeText(bytes)"))
            assertTrue(path, !source.contains("bytes.toString(Charsets.UTF_8)"))
        }
    }

    @Test
    fun diesel_picksTheTransactionSheetOverALargerHelpSheet() {
        val help = (1..50).map { listOf("Note $it: how to read this report") }
        val fuel = listOf(listOf("Date", "Location", "Gallons", "Price / gal", "Amount")) +
            (1..5).map { listOf("2026-08-1$it", "Pilot, Garner NC", "50.00", "3.80", "190.00") }
        val bytes = MinimalXlsxBuilder.buildSheets(listOf(help, fuel))
        assertEquals(fuel, XlsxWorkbookReader.readPrimaryTable(bytes))
        val result = DieselSpreadsheetParser.parse(bytes, "Fleet_2026-08-10-2026-08-16.xlsx")
        assertEquals(5, result.fills.size)
    }

    private fun readMainSource(path: String): String {
        val candidates = listOf(
            java.io.File("src/main/java/$path"),
            java.io.File("app/src/main/java/$path"),
            java.io.File("truckerload/app/src/main/java/$path"),
        )
        return candidates.firstOrNull(java.io.File::isFile)?.readText()
            ?: error("Missing source $path")
    }
}
