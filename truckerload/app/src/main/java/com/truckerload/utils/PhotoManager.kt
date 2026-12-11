package com.truckerload.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

class PhotoManager(private val context: Context) {

    /**
     * Premium proof stamp: date/time, city, ZIP and GPS printed on the photo. When false
     * (free plan) the photo keeps only the trip title, and no location is printed.
     */
    @Volatile
    var proofStamp: Boolean = true

    private val photosDir: File
        get() = MediaStorage.photosDir(context)

    fun savePhoto(
        bitmap: Bitmap,
        locationData: LocationData,
        timestamp: Long = System.currentTimeMillis(),
        tripId: String? = null,
        loadDate: String? = null,
        watermarkTitle: String? = null,
    ): File {
        val fileName = if (!tripId.isNullOrBlank()) {
            AttachmentNaming.buildFileName(tripId, loadDate.orEmpty(), timestamp, "jpg")
        } else {
            "photo_${formatTimestampFile(timestamp)}_${timestamp}.jpg"
        }
        val file = File(photosDir, fileName)
        val scaled = scaleDownIfNeeded(bitmap, MAX_EDGE_PX)
        val watermarked = addWatermark(
            bitmap = scaled,
            locationData = locationData,
            timestamp = timestamp,
            title = watermarkTitle?.takeIf { it.isNotBlank() } ?: tripId,
        )
        if (scaled !== bitmap) scaled.recycle()
        try {
            writeJpegAtomically(watermarked, file)
        } finally {
            if (watermarked !== bitmap) {
                watermarked.recycle()
            }
        }
        return file
    }

    /**
     * Writes beside the target and renames, so a full disk or a killed process never leaves
     * a truncated JPEG that a database row then points at. A failed encode is an error
     * the caller shows, not a silent empty file.
     */
    private fun writeJpegAtomically(bitmap: Bitmap, target: File) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        try {
            val encoded = FileOutputStream(tmp).use { out ->
                val ok = bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                out.flush()
                out.fd.sync()
                ok
            }
            if (!encoded || tmp.length() <= 0L) throw IOException("JPEG encode failed")
            if (!tmp.renameTo(target)) throw IOException("could not move the photo into place")
        } finally {
            if (tmp.exists()) tmp.delete()
        }
    }

    fun addWatermark(
        bitmap: Bitmap,
        locationData: LocationData,
        timestamp: Long,
        title: String? = null,
    ): Bitmap {
        val result = bitmap.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(result)
        val scale = result.width / 1080f
        val padding = 40f * scale
        val lineSpacing = 14f * scale
        val textSize = 40f * scale

        val unknown = context.getString(com.truckerload.R.string.watermark_unknown)
        val header = title?.takeIf { it.isNotBlank() }
            ?: context.getString(com.truckerload.R.string.watermark_app_name)
        val dateLine = formatDateTime(timestamp)
        val lines = if (!proofStamp) {
            listOf(header)
        } else {
            listOf(
                header,
                dateLine,
                locationData.cityStateLine.ifBlank { unknown },
                locationData.zipCode.ifBlank { unknown },
                resolveGpsWatermarkLine(
                    hasCoordinates = locationData.hasCoordinates,
                    coordinatesLine = locationData.coordinatesLine,
                    unknownLabel = unknown,
                ),
            )
        }

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            this.textSize = textSize
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setShadowLayer(6f * scale, 0f, 2f * scale, Color.BLACK)
        }

        val lineHeight = textPaint.fontSpacing
        var currentY = padding + lineHeight

        lines.forEach { line ->
            val textWidth = textPaint.measureText(line)
            val x = result.width - padding - textWidth
            canvas.drawText(line, x, currentY, textPaint)
            currentY += lineHeight + lineSpacing
        }

        return result
    }

    companion object {
        const val JPEG_QUALITY = 90
        const val MAX_EDGE_PX = 2048

        private val timestampPattern = "yyyyMMdd_HHmmss"
        const val DATE_TIME_PATTERN = "MM/dd/yyyy h:mm a" // US proof stamp: brokers read month first.
        private val timestampFormatRef = AtomicReference(SimpleDateFormat(timestampPattern, Locale.US))
        private val dateTimeFormatRef = AtomicReference(SimpleDateFormat(DATE_TIME_PATTERN, Locale.US))

        private fun formatTimestampFile(timestamp: Long): String =
            synchronized(timestampFormatRef) {
                timestampFormatRef.get().format(Date(timestamp))
            }

        fun formatDateTime(timestamp: Long): String =
            synchronized(dateTimeFormatRef) {
                dateTimeFormatRef.get().format(Date(timestamp))
            }

        fun scaleDownIfNeeded(bitmap: Bitmap, maxEdge: Int = MAX_EDGE_PX): Bitmap {
            val maxDim = maxOf(bitmap.width, bitmap.height)
            if (maxDim <= maxEdge) return bitmap
            val scale = maxEdge.toFloat() / maxDim
            val w = (bitmap.width * scale).toInt().coerceAtLeast(1)
            val h = (bitmap.height * scale).toInt().coerceAtLeast(1)
            return Bitmap.createScaledBitmap(bitmap, w, h, true)
        }

        /** Pure title resolution for tests (no Android Context). */
        fun resolveWatermarkTitle(watermarkTitle: String?, tripId: String?, fallback: String): String =
            watermarkTitle?.takeIf { it.isNotBlank() }
                ?: tripId?.takeIf { it.isNotBlank() }
                ?: fallback

        /** When GPS fix is missing, watermark shows [unknownLabel] instead of coordinates. */
        fun resolveGpsWatermarkLine(
            hasCoordinates: Boolean,
            coordinatesLine: String,
            unknownLabel: String,
        ): String = if (!hasCoordinates) unknownLabel else coordinatesLine
    }
}
