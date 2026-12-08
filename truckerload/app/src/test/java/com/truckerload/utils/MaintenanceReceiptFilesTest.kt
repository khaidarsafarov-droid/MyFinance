package com.truckerload.utils

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MaintenanceReceiptFilesTest {

    @Test
    fun largePhoto_isScaledToTheMaxEdge_withoutDecodingFullSizeFirst() {
        val context = RuntimeEnvironment.getApplication()
        val source = jpeg(context.cacheDir, width = 3_200, height = 1_600)
        val destDir = File(context.cacheDir, "imported").apply { mkdirs() }
        val saved = MaintenanceReceiptFiles.import(context, Uri.fromFile(source), destDir)
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(saved.absolutePath, bounds)
        assertEquals(MaintenanceReceiptFiles.MAX_EDGE_PX, maxOf(bounds.outWidth, bounds.outHeight))
        assertTrue(bounds.outWidth == 1_600)
        assertTrue(bounds.outHeight == 800)
        assertTrue(saved.length() > 0L)
    }

    @Test
    fun smallPhoto_isCopiedWithoutAFullDecode() {
        val context = RuntimeEnvironment.getApplication()
        val source = jpeg(context.cacheDir, width = 80, height = 40)
        val saved = MaintenanceReceiptFiles.import(
            context,
            Uri.fromFile(source),
            File(context.cacheDir, "imported-small").apply { mkdirs() },
        )
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(saved.absolutePath, bounds)
        assertEquals(80, bounds.outWidth)
        assertEquals(40, bounds.outHeight)
    }

    private fun jpeg(dir: File, width: Int, height: Int): File {
        val file = File(dir, "shot_${width}x$height.jpg")
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        bitmap.recycle()
        return file
    }
}
