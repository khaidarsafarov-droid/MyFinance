package com.truckerload.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LoadImporterTest {

    @Test
    fun parseFractionalMilesAndRates() {
        val rows = LoadImporter.parseExportText(
            "20.10.2026 | Garner, NC → Dallas, TX | 123.5 mi | \$1,200.50",
        )
        assertEquals(1, rows.size)
        assertEquals(123.5, rows.single().totalMiles, 0.0001)
        assertEquals(1200.50, rows.single().totalRate, 0.0001)
    }

    @Test
    fun parseKilometersIntoStoredMiles() {
        val rows = LoadImporter.parseExportText(
            "20.10.2026 | Garner, NC -> Dallas, TX | 160.9344 km | \$900",
        )
        assertEquals(1, rows.size)
        assertEquals(100.0, rows.single().totalMiles, 0.001)
    }

    @Test
    fun tripIdStaysStableWhenALineIsInsertedAbove() {
        val garner = "20.10.2026 | Garner, NC → Dallas, TX | 100 mi | \$500"
        val chicago = "21.10.2026 | Chicago, IL → Atlanta, GA | 200 mi | \$800"
        val alone = LoadImporter.toLoads(LoadImporter.parseExportText(garner)).single().tripId
        val afterInsert = LoadImporter.toLoads(LoadImporter.parseExportText("$chicago\n$garner"))
        val garnerId = afterInsert.single { it.pointA.contains("Garner") }.tripId
        val chicagoId = afterInsert.single { it.pointA.contains("Chicago") }.tripId
        assertEquals(alone, garnerId)
        assertNotEquals(garnerId, chicagoId)
        assertTrue(garnerId.startsWith("EXP-"))
    }
}
