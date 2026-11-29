package com.truckerload.presentation.premium

import android.graphics.Bitmap
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.truckerload.domain.premium.PremiumFeature
import com.truckerload.domain.premium.ShownTouch
import com.truckerload.domain.premium.TrialNumbers
import com.truckerload.domain.premium.TrialTouch
import com.truckerload.presentation.theme.LocalBrandPalette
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

/** Review renders of the three trial touches and the day-15 teaser. Not golden-image tests. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ru-rRU-w390dp-h900dp")
class TrialTouchScreenshotTest {
    private val numbers = TrialNumbers(loads = 9, grossCents = 1_845_000L, miles = 7_200.0, dieselCents = 512_000L)

    @Test
    fun weekRecap() = render("trial_touch1_ru.png") { Sheet(TrialTouch.WEEK_RECAP, daysLeft = 7) }

    @Test
    fun valueReport() = render("trial_touch2_ru.png") { Sheet(TrialTouch.VALUE_REPORT, daysLeft = 2) }

    @Test
    fun trialEnded() = render("trial_touch3_ru.png") { Sheet(TrialTouch.TRIAL_ENDED, daysLeft = 0) }

    @Test
    fun blurTeaser() = render("trial_teaser_ru.png") {
        PremiumBlurTeaser(feature = PremiumFeature.ANALYTICS, onBack = {}) {
            Column(Modifier.padding(24.dp)) {
                repeat(12) { Text("Неделя ${it + 1}: \$${2_000 + it * 137} · RPM 2.${40 + it}", fontSize = 20.sp) }
            }
        }
    }

    @Composable
    private fun Sheet(touch: TrialTouch, daysLeft: Int) {
        Box(Modifier.fillMaxSize().background(LocalBrandPalette.current.card)) {
            TrialTouchContent(ShownTouch(touch, numbers, daysLeft), onDismiss = {})
        }
    }

    private fun render(name: String, content: @Composable () -> Unit) {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent {
            TruckerLoadTheme(darkTheme = true, dynamicColor = false, reduceMotion = true) { content() }
        }
        val metrics = activity.resources.displayMetrics
        val width = metrics.widthPixels.coerceAtLeast(1)
        val height = metrics.heightPixels.coerceAtLeast(1)
        val decor = activity.window.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
        )
        decor.layout(0, 0, width, height)
        val looper = shadowOf(Looper.getMainLooper())
        repeat(8) { looper.idle() }
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        decor.draw(android.graphics.Canvas(bitmap))
        runCatching {
            FileOutputStream(File("/tmp", name)).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        assertTrue("render $name should be phone width", bitmap.width >= 300)
    }
}
