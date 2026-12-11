package com.truckerload.domain.import.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvLoadParserTest {

    @Test
    fun splitCsvLine_respectsQuotedCommas() {
        val cols = CsvLoadParser.splitCsvLine(
            """T-1,2500,"SWF2, Garner, NC","TOL3, Perrysburg, OH",850""",
        )
        assertEquals(listOf("T-1", "2500", "SWF2, Garner, NC", "TOL3, Perrysburg, OH", "850"), cols)
    }

    @Test
    fun parse_bomSemicolonAndTabExports() {
        val bom = "\uFEFFtrip_id;date;total_rate\nT-BOM;2026-03-01;1500\n"
        val bomLoad = CsvLoadParser().parse(bom).single()
        assertEquals("T-BOM", bomLoad.tripId)
        assertEquals(150_000L, bomLoad.totalRate.cents)
        assertEquals("2026-03-01", bomLoad.date)
        val tabs = "trip_id\tdate\ttotal_rate\nT-TAB\t2026-03-02\t900\n"
        val tabLoad = CsvLoadParser().parse(tabs).single()
        assertEquals("T-TAB", tabLoad.tripId)
        assertEquals(90_000L, tabLoad.totalRate.cents)
    }

    @Test
    fun parse_facilityCityStateAddress() {
        val csv = """
            tripId,rate,miles,origin,destination,date
            T-116KYL6KW,2500.00,850,"SWF2, Garner, NC","TOL3, Perrysburg, OH",2026-03-01
        """.trimIndent()

        val loads = CsvLoadParser().parse(csv)
        assertEquals(1, loads.size)
        val load = loads.single()
        assertEquals("Garner", load.stops.first().city)
        assertEquals("NC", load.stops.first().state)
        assertEquals("SWF2", load.stops.first().facilityCode)
        assertEquals("Perrysburg", load.stops.last().city)
        assertEquals("OH", load.stops.last().state)
        assertEquals("2026-03-01", load.date)
    }

    @Test
    fun parse_sanitizesAbsurdMilesTypo() {
        val csv = """
            tripId,rate,miles,origin,destination,date
            T-TYPO1,1827.81,182781,Austin TX,Dallas TX,2026-03-01
        """.trimIndent()
        val loads = CsvLoadParser().parse(csv)
        assertEquals(1, loads.size)
        assertTrue(loads.single().totalMiles < 10_000.0)
        assertEquals(1827.81, loads.single().totalMiles, 0.01)
    }

    @Test
    fun parse_ignoresCorporateColumnAsRate() {
        val csv = """
            tripId,corporate,miles,origin,destination,date
            T-CORP,9999,850,Austin TX,Dallas TX,2026-03-01
        """.trimIndent()
        assertTrue(CsvLoadParser().parse(csv).isEmpty())
    }

    @Test
    fun headerHasToken_doesNotMatchRateInsideCorporate() {
        assertTrue(CsvLoadParser.headerHasToken("total rate", setOf("rate")))
        assertTrue(CsvLoadParser.headerHasToken("trip_id", setOf("trip", "tripid")))
        assertTrue(!CsvLoadParser.headerHasToken("corporate", setOf("rate")))
        assertTrue(!CsvLoadParser.headerHasToken("milestone", setOf("trip", "tripid")))
    }

    @Test
    fun parse_prefersTotalRateOverRatePerMileAndSkipsDeadhead() {
        val csv = """
            trip_date,trip_id,rate_per_mile,total_rate,deadhead_miles,total_miles,origin,destination
            2026-03-01,T-116KYL6KW,2.50,2500.00,40,1000,"Garner, NC","Perrysburg, OH"
        """.trimIndent()
        val load = CsvLoadParser().parse(csv).single()
        assertEquals("T-116KYL6KW", load.tripId)
        assertEquals(250_000L, load.totalRate.cents)
        assertEquals(1000.0, load.totalMiles, 0.01)
        assertEquals("2026-03-01", load.date)
    }

    @Test
    fun parse_readsPointAAndPointBFromIosExport() {
        val csv = """
            trip_id,date,point_a,point_b,total_rate,total_miles
            T-116KYL6KW,2025-08-04,"Garner, NC","Perrysburg, OH",2500.00,850.00
        """.trimIndent()
        val load = CsvLoadParser().parse(csv).single()
        assertEquals("Garner", load.stops.first().city)
        assertEquals("NC", load.stops.first().state)
        assertEquals("Perrysburg", load.stops.last().city)
        assertEquals("OH", load.stops.last().state)
    }

    @Test
    fun parse_rejectsUndatedRows() {
        val csv = """
            tripId,rate,miles,origin,destination
            T-NODATE,2500.00,850,Austin TX,Dallas TX
        """.trimIndent()
        assertTrue(CsvLoadParser().parse(csv).isEmpty())
    }

    @Test
    fun parse_tabRowWithEmptyFirstColumnKeepsItsColumns() {
        val tsv = "note\ttrip_id\tdate\ttotal_rate\n\tT-100\t2026-03-01\t1500\n"
        val load = CsvLoadParser().parse(tsv).single()
        assertEquals("T-100", load.tripId)
        assertEquals("2026-03-01", load.date)
        assertEquals(150_000L, load.totalRate.cents)
    }

    @Test
    fun delimiterOf_ignoresQuotedCommasAndLeadingBlankLines() {
        assertEquals(';', CsvLoadParser.delimiterOf("\"Trip ID\";\"Origin (City, State)\";\"Total Rate, USD\";\"Date\""))
        assertEquals(';', CsvLoadParser.delimiterOf("\n\ntrip_id;date;total_rate\nT-1;2026-03-01;1500"))
        assertEquals('\t', CsvLoadParser.delimiterOf("\ntrip_id\tdate\ttotal_rate"))
        assertEquals(',', CsvLoadParser.delimiterOf("trip_id,date,total_rate"))
        assertEquals(',', CsvLoadParser.delimiterOf("no delimiter here"))
    }

    @Test
    fun parse_semicolonExportWithQuotedCommasAndLeadingBlankLine() {
        val csv = "\n\"Trip ID\";\"Origin (City, State)\";\"Total Rate, USD\";\"Date\"\n" +
            "T-SEMI;\"Garner, NC\";2100;2026-03-01\n"
        val load = CsvLoadParser().parse(csv).single()
        assertEquals("T-SEMI", load.tripId)
        assertEquals(210_000L, load.totalRate.cents)
    }

    @Test
    fun parse_windowsCrlfExportReadsEveryRowWithoutCarriageReturns() {
        val csv = "Trip ID,Date,Total Rate,Miles\r\nT-CR1,2026-03-01,2100,700\r\nT-CR2,2026-03-02,1800,600\r\n"
        assertEquals(ImportMessageType.CSV, MessageTypeDetector.detect(csv))
        val loads = CsvLoadParser().parse(csv)
        assertEquals(listOf("T-CR1", "T-CR2"), loads.map { it.tripId })
        assertEquals(listOf(210_000L, 180_000L), loads.map { it.totalRate.cents })
        assertTrue(loads.none { it.tripId.contains('\r') || it.date.contains('\r') })
        val tabs = "trip_id\tdate\ttotal_rate\r\nT-CRT\t2026-03-02\t900\r\n"
        assertEquals(90_000L, CsvLoadParser().parse(tabs).single().totalRate.cents)
    }

    @Test
    fun parse_readsLinehaulAsTheRate() {
        for (header in listOf("linehaul", "line_haul", "Line Haul")) {
            val csv = """
                trip_id,$header,fuel_rate,date
                T-LH1,1800.00,0.45,2026-03-01
            """.trimIndent()
            val load = CsvLoadParser().parse(csv).single()
            assertEquals("header $header", 180_000L, load.totalRate.cents)
        }
    }

    @Test
    fun parse_ratePerMileIsNotMiles() {
        val csv = """
            trip_id,rate_per_mile,loaded_miles,total_rate,date
            T-RPM1,2.50,1000,2500.00,2026-03-01
        """.trimIndent()
        val load = CsvLoadParser().parse(csv).single()
        assertEquals(1000.0, load.totalMiles, 0.01)

        val noMiles = """
            trip_id,total_rate_per_mile,total_rate,date
            T-RPM2,2.50,2500.00,2026-03-01
        """.trimIndent()
        assertEquals(0.0, CsvLoadParser().parse(noMiles).single().totalMiles, 0.01)
    }

    @Test
    fun parse_tripIdBeatsTripStatus() {
        val csv = """
            Trip Status,Trip Miles,Trip ID,Total Rate,Date
            Completed,850,T-ID9,2100.00,2026-03-01
        """.trimIndent()
        val load = CsvLoadParser().parse(csv).single()
        assertEquals("T-ID9", load.tripId)
        assertEquals(850.0, load.totalMiles, 0.01)
    }

    @Test
    fun parse_secondaryRatesDoNotBecomeTheTotal() {
        val csv = """
            trip_id,hourly_rate,tax_rate,rate/mi,rate,date
            T-SEC,25.00,0.13,2.10,1950.00,2026-03-01
        """.trimIndent()
        assertEquals(195_000L, CsvLoadParser().parse(csv).single().totalRate.cents)
    }
}
