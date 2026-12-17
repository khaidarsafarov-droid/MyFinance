package com.truckerload.utils

import com.truckerload.domain.model.Load
import com.truckerload.domain.model.Stop
import com.truckerload.domain.model.StopType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.truckerload.domain.money.Money

class CsvExporterTest {

    @Test
    fun `header matches export contract`() {
        assertEquals("trip_id,date,point_a,point_b,total_rate,total_miles,rpm,stops,week,year", CsvExporter.CSV_HEADER)
    }

    @Test
    fun `formatLoadCsvRow escapes route and computes rpm`() {
        val load = Load(
            id = "1",
            tripId = "T-1",
            date = "2026-06-10",
            totalRate = Money.fromDollars(2460.0),
            totalMiles = 1000.0,
            pointA = "Hopewell Junction, NY",
            pointB = "Garner, NC",
            puCount = 1,
            delCount = 1,
            weekNumber = 24,
            year = 2026,
            rawMessage = "",
            parsedAt = 1L,
            updatedAt = 1L,
            stops = listOf(
                Stop(
                    id = 1,
                    loadId = "1",
                    stopNumber = 1,
                    type = StopType.PU,
                    puNumber = null,
                    note = null,
                    scheduledTime = "",
                    timezone = "UTC",
                    facilityCode = null,
                    fullAddress = "Hopewell Junction, NY",
                    city = "Hopewell Junction",
                    state = "NY",
                    zip = "",
                ),
                Stop(
                    id = 2,
                    loadId = "1",
                    stopNumber = 2,
                    type = StopType.DEL,
                    puNumber = null,
                    note = null,
                    scheduledTime = "",
                    timezone = "UTC",
                    facilityCode = null,
                    fullAddress = "Garner, NC",
                    city = "Garner",
                    state = "NC",
                    zip = "",
                ),
            ),
        )

        val row = CsvExporter.formatLoadCsvRow(load)
        assertEquals("T-1,2026-06-10,\"Hopewell Junction, NY\",\"Garner, NC\",2460.00,1000.00,2.46,2,24,2026", row)
    }

    @Test
    fun formatLoadCsvRow_escapesQuotesAndCommasInRoute() {
        val load = Load(
            id = "2",
            tripId = "T-2",
            date = "2026-06-11",
            totalRate = Money.fromDollars(500.0),
            totalMiles = 100.0,
            pointA = "Hopewell \"Junction\", NY",
            pointB = "Garner, NC",
            puCount = 1,
            delCount = 1,
            weekNumber = 24,
            year = 2026,
            rawMessage = "",
            parsedAt = 1L,
            updatedAt = 1L,
            stops = listOf(
                Stop(
                    id = 1,
                    loadId = "2",
                    stopNumber = 1,
                    type = StopType.PU,
                    puNumber = null,
                    note = null,
                    scheduledTime = "",
                    timezone = "UTC",
                    facilityCode = null,
                    fullAddress = "Hopewell \"Junction\", NY",
                    city = "Hopewell \"Junction\"",
                    state = "NY",
                    zip = "",
                ),
                Stop(
                    id = 2,
                    loadId = "2",
                    stopNumber = 2,
                    type = StopType.DEL,
                    puNumber = null,
                    note = null,
                    scheduledTime = "",
                    timezone = "UTC",
                    facilityCode = null,
                    fullAddress = "Garner, NC",
                    city = "Garner",
                    state = "NC",
                    zip = "",
                ),
            ),
        )
        val row = CsvExporter.formatLoadCsvRow(load)
        // Quotes in city are doubled; commas keep the field quoted.
        assertTrue(row.startsWith("T-2,2026-06-11,\""))
        assertTrue(row.contains("500.00"))
        assertTrue(row.contains("\"Hopewell \"\"Junction\"\", NY\""))
    }

    @Test
    fun fileStartsWithBomAndHeaderAndUsesDatedName() {
        val text = CsvExporter.csvText(emptyList())
        assertEquals("\uFEFF" + CsvExporter.CSV_HEADER + "\n", text)
        assertEquals("TruckoRig-loads-2026-12-16.csv", CsvExporter.fileName(java.time.LocalDate.of(2026, 12, 16)))
    }
}
