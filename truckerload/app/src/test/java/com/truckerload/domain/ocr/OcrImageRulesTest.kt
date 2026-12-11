package com.truckerload.domain.ocr

import org.junit.Assert.assertEquals
import org.junit.Test

/** Same cases as iOS `OCRImageRulesTests`. */
class OcrImageRulesTest {
    @Test
    fun smallPageRendersAt200Dpi() {
        assertEquals(PixelSize(833, 1111), OcrImageRules.ocrPixels(300.0, 400.0))
    }

    @Test
    fun letterPageIsCappedAt2048() {
        assertEquals(PixelSize(1583, 2048), OcrImageRules.ocrPixels(612.0, 792.0))
    }

    @Test
    fun hugePageIsCappedAt2048() {
        assertEquals(PixelSize(1024, 2048), OcrImageRules.ocrPixels(1224.0, 2448.0))
    }

    @Test
    fun landscapeA4() {
        assertEquals(PixelSize(2048, 1447), OcrImageRules.ocrPixels(842.0, 595.0))
    }

    @Test
    fun storedPhotoShrinksTo1600() {
        assertEquals(PixelSize(1200, 1600), OcrImageRules.storedPixels(3000, 4000))
    }

    @Test
    fun smallPhotoIsNotUpscaled() {
        assertEquals(PixelSize(800, 600), OcrImageRules.storedPixels(800, 600))
    }
}
