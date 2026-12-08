package com.truckerload.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.core.graphics.scale
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream

/**
 * Copies a receipt into app storage. Large camera frames are measured with
 * [BitmapFactory.Options.inJustDecodeBounds] and scaled to [MAX_EDGE_PX] so a
 * 12–50 MP photo is not decoded at full size.
 */
object MaintenanceReceiptFiles {

    const val MAX_EDGE_PX = 1_600
    private const val JPEG_QUALITY = 85
    private const val ROTATE_QUARTER = 90
    private const val ROTATE_HALF = 180
    private const val ROTATE_THREE_QUARTERS = 270

    fun import(context: Context, source: Uri, directory: File): File {
        directory.mkdirs()
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open(context, source).use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) error("photo_failed")
        val dest = File(directory, "receipt_${System.currentTimeMillis()}.jpg")
        val longEdge = maxOf(bounds.outWidth, bounds.outHeight)
        if (longEdge <= MAX_EDGE_PX) {
            copyBytes(context, source, dest)
            return dest
        }
        writeScaled(context, source, dest, longEdge)
        return dest
    }

    fun deleteQuietly(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching { File(path).delete() }
    }

    private fun copyBytes(context: Context, source: Uri, dest: File) {
        open(context, source).use { input ->
            FileOutputStream(dest).use { output -> input.copyTo(output) }
        }
        if (dest.length() <= 0L) {
            dest.delete()
            error("photo_failed")
        }
    }

    private fun writeScaled(context: Context, source: Uri, dest: File, longEdge: Int) {
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(longEdge)
        }
        val decoded = open(context, source).use { BitmapFactory.decodeStream(it, null, options) }
            ?: error("photo_failed")
        val oriented = rotate(decoded, rotationDegrees(context, source))
        val scaled = scaleToMaxEdge(oriented)
        var wrote = false
        try {
            wrote = FileOutputStream(dest).use { output ->
                scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
            }
        } finally {
            if (scaled !== oriented) scaled.recycle()
            if (oriented !== decoded) oriented.recycle()
            if (!decoded.isRecycled) decoded.recycle()
            if (!wrote) dest.delete()
        }
        if (!wrote) error("photo_failed")
    }

    private fun sampleSize(longEdge: Int): Int {
        var sample = 1
        while (longEdge / (sample * 2) >= MAX_EDGE_PX) sample *= 2
        return sample
    }

    private fun scaleToMaxEdge(source: Bitmap): Bitmap {
        val longEdge = maxOf(source.width, source.height)
        if (longEdge <= MAX_EDGE_PX) return source
        val scale = MAX_EDGE_PX.toFloat() / longEdge.toFloat()
        val width = (source.width * scale).toInt().coerceAtLeast(1)
        val height = (source.height * scale).toInt().coerceAtLeast(1)
        return source.scale(width, height)
    }

    private fun rotate(source: Bitmap, degrees: Int): Bitmap {
        if (degrees == 0) return source
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    private fun rotationDegrees(context: Context, uri: Uri): Int {
        val orientation = runCatching {
            open(context, uri).use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            }
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        return when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> ROTATE_QUARTER
            ExifInterface.ORIENTATION_ROTATE_180 -> ROTATE_HALF
            ExifInterface.ORIENTATION_ROTATE_270 -> ROTATE_THREE_QUARTERS
            else -> 0
        }
    }

    private fun open(context: Context, uri: Uri) = context.contentResolver.openInputStream(uri) ?: error("photo_failed")
}
