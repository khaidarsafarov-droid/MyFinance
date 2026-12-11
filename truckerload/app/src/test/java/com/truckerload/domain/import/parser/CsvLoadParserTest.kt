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
}
