package com.truckerload.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TaxPerDiemExporterTest {

    @Test
    fun buildCsv_includesSummaryAndSortedDays() {
        val csv = TaxPerDiemExporter.buildCsv(
            year = 2026,
            dates = setOf("2026-06-03", "2026-06-01"),
            dieselDeductions = 120.5,
            grossIncome = 50_000.0,
        )
        assertTrue(csv.contains("# per_diem_days,2"))
        assertTrue(csv.contains("# per_diem_total_usd,160.00"))
        assertTrue(csv.contains("# per_diem_deductible_usd,128.00"))
        assertTrue(csv.contains(TaxPerDiemExporter.CSV_HEADER))
        val lines = csv.lines().filter { it.startsWith("2026-") }
        assertEquals(listOf("2026-06-01,80.00,64.00", "2026-06-03,80.00,64.00"), lines)
    }

    @Test
    fun buildCsv_usesThe69RateBeforeOctober2024() {
        val csv = TaxPerDiemExporter.buildCsv(
            year = 2024,
            dates = setOf("2024-09-30", "2024-10-01"),
            dieselDeductions = 0.0,
            grossIncome = 0.0,
        )
        assertTrue(csv.contains("# per_diem_total_usd,149.00"))
        assertTrue(csv.contains("# per_diem_deductible_usd,119.20"))
        val lines = csv.lines().filter { it.startsWith("2024-") }
        assertEquals(listOf("2024-09-30,69.00,55.20", "2024-10-01,80.00,64.00"), lines)
    }
}
