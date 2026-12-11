package com.truckerload.presentation.screens.scanner

import org.junit.Assert.assertEquals
import org.junit.Test

class ScanReviewFormatTest {
    @Test
    fun formatsEngineValuesForUsDrivers() {
        assertEquals("$438.02", ScanReviewFormat.value("totalCents", "43802"))
        assertEquals("$1,450.00", ScanReviewFormat.value("netCents", "145000"))
        assertEquals("112.345", ScanReviewFormat.value("gallonsMilli", "112345"))
        assertEquals("$3.899", ScanReviewFormat.value("ppgMilli", "3899"))
        assertEquals("Dec 9, 2026", ScanReviewFormat.value("date", "2026-12-09"))
        assertEquals("garbage", ScanReviewFormat.value("date", "garbage"))
    }
}
