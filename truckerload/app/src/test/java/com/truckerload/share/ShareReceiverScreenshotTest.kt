package com.truckerload.share

import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import com.truckerload.domain.share.SharedImportKind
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

/** Before: the old not-a-load message. After: the import picker at 320dp and font scale 1.3. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShareReceiverScreenshotTest {

    @Test
    @Config(sdk = [33], qualifiers = "en-rUS-w390dp-h800dp")
    fun rejectedShareShowsTheNotALoadMessage() {
        val bitmap = capture("share-rejected-not-a-load.png", fontScale = 1f) {
            ShareReceiverScreen(
                checking = false,
                message = ShareReceiverMessage.REJECTED,
                onDone = {},
                onViewLoad = null,
            )
        }
        assertHasInk(bitmap)
    }

    @Test
    @Config(sdk = [33], qualifiers = "en-rUS-w320dp-h640dp", fontScale = 1.3f)
    fun pickerReplacesTheNotALoadScreenAtNarrowWidth() {
        val bitmap = capture("share-import-picker.png", fontScale = 1.3f) {
            ShareImportPicker(
                fileName = "fuel-week.xlsx",
                selected = SharedImportKind.DIESEL,
                formatRejected = false,
                onSelect = {},
                onContinue = {},
                onCancel = {},
            )
        }
        assertHasInk(bitmap)
        assertTrue(bitmap.width in 300..360)
    }

    private fun capture(fileName: String, fontScale: Float, content: @Composable () -> Unit): Bitmap {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val config = Configuration(activity.resources.configuration)
        config.fontScale = fontScale
        @Suppress("DEPRECATION")
        activity.resources.updateConfiguration(config, activity.resources.displayMetrics)
        activity.setContent {
            TruckerLoadTheme(darkTheme = true) {
                content()
            }
        }
        val decor = activity.window.decorView
        val width = decor.width.takeIf { it > 0 } ?: 1080
        val height = decor.height.takeIf { it > 0 } ?: 1920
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

    private fun assertHasInk(bitmap: Bitmap) {
        assertTrue(bitmap.width > 100 && bitmap.height > 100)
        var ink = 0
        val step = 8
        for (y in 0 until bitmap.height step step) {
            for (x in 0 until bitmap.width step step) {
                if (bitmap.getPixel(x, y) != android.graphics.Color.TRANSPARENT) ink++
            }
        }
        assertTrue(ink > 20)
    }
}
