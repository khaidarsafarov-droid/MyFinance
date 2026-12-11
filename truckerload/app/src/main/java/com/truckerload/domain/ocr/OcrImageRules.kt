package com.truckerload.domain.ocr

import kotlin.math.max
import kotlin.math.roundToInt

/** Pixel size for a page or photo: the same numbers on Android and iOS (`OCRImageRules`). */
data class PixelSize(val width: Int, val height: Int)

object OcrImageRules {
    /** Image-only PDF pages are rendered for OCR at 200 DPI, longest edge capped at 2048 px. */
    const val OCR_DPI = 200
    const val OCR_MAX_EDGE_PX = 2048

    /** Scan pages stored in a PDF: JPEG quality 75, longest edge 1600 px (20 pages stay under 5 MB). */
    const val STORED_MAX_EDGE_PX = 1600
    const val STORED_JPEG_QUALITY = 75

    private const val POINTS_PER_INCH = 72.0

    /** Scale from PDF points to OCR pixels. */
    fun ocrScale(widthPt: Double, heightPt: Double): Double {
        val longest = max(widthPt, heightPt).coerceAtLeast(1.0)
        val dpiScale = OCR_DPI / POINTS_PER_INCH
        return minOf(dpiScale, OCR_MAX_EDGE_PX / longest)
    }

    fun ocrPixels(widthPt: Double, heightPt: Double): PixelSize {
        val scale = ocrScale(widthPt, heightPt)
        return PixelSize(
            (widthPt * scale).roundToInt().coerceIn(1, OCR_MAX_EDGE_PX),
            (heightPt * scale).roundToInt().coerceIn(1, OCR_MAX_EDGE_PX),
        )
    }

    /** Size a scan page is stored at; never upscales. */
    fun storedPixels(width: Int, height: Int): PixelSize {
        val longest = max(width, height)
        if (longest <= STORED_MAX_EDGE_PX || longest <= 0) return PixelSize(width, height)
        val scale = STORED_MAX_EDGE_PX.toDouble() / longest
        return PixelSize(
            (width * scale).roundToInt().coerceAtLeast(1),
            (height * scale).roundToInt().coerceAtLeast(1),
        )
    }
}
