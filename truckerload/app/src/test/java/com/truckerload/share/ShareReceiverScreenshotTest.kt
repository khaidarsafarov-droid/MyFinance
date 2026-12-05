package com.truckerload.share

import android.graphics.Bitmap
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import com.truckerload.domain.share.ShareImportType
import com.truckerload.domain.share.SharedFileFormat
import com.truckerload.presentation.theme.TruckerLoadTheme
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** Before: the old "not a load" screen. After: the type picker that replaced it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShareReceiverScreenshotTest {

    @Test
    @Config(sdk = [33], qualifiers = "en-rUS-w320dp-h640dp", fontScale = 1.3f)
    fun beforeAndAfterAtNarrowWidthAndLargeFont() {
        val before = capture("share-rejected-not-a-load.png") {
            ShareReceiverScreen(
                checking = false,
                message = ShareReceiverMessage.REJECTED,
                onDone = {},
                onViewLoad = null,
            )
        }
        val files = listOf(
            ShareKeptFile(
                path = "/cache/fuel.xlsx",
                displayName = "fuel.xlsx",
                mime = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                format = SharedFileFormat.XLSX,
                text = "",
            ),
        )
        val rows = SharePickerRows.rows(files)
        val after = capture("share-type-picker.png") {
            ShareTypePickerScreen(
                rows = rows,
                selected = ShareImportType.DIESEL,
                fileLabel = "fuel.xlsx",
                showXlsHint = false,
                onSelect = {},
                onImport = {},
                onCancel = {},
            )
        }
        assertTrue(before.width in 300..360)
        assertTrue(after.width in 300..360)
        assertTrue(ink(before) > 20)
        assertTrue(ink(after) > 20)
    }

    private fun capture(fileName: String, content: @Composable () -> Unit): Bitmap {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent {
            TruckerLoadTheme(darkTheme = true) { content() }
        }
        val decor = activity.window.decorView
        val width = decor.width.takeIf { it > 0 } ?: 320
        val height = decor.height.takeIf { it > 0 } ?: 640
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
        )
        decor.layout(0, 0, width, height)
        repeat(6) { shadowOf(Looper.getMainLooper()).idle() }
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        decor.draw(android.graphics.Canvas(bitmap))
        listOf(File("/tmp"), File("/opt/cursor/artifacts")).forEach { dir ->
            runCatching {
                dir.mkdirs()
                FileOutputStream(File(dir, fileName)).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
            }
        }
        return bitmap
    }

    private fun ink(bitmap: Bitmap): Int {
        var count = 0
        val step = 8
        for (y in 0 until bitmap.height step step) {
            for (x in 0 until bitmap.width step step) {
                if (bitmap.getPixel(x, y) != android.graphics.Color.TRANSPARENT) count++
            }
        }
        return count
    }
}
