package com.truckerload.presentation.premium

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.truckerload.domain.premium.PremiumFeature
import com.truckerload.domain.premium.PremiumOfferQuote
import com.truckerload.domain.premium.PremiumPlan
import com.truckerload.domain.premium.PremiumPlanQuote
import com.truckerload.domain.premium.PremiumPolicy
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

/**
 * Phone-width dark paywall captures. The quote is a sample Play payload
 * ($4.99 / month, $49.99 / year) so the picture does not wait on Billing.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PaywallScreenshotTest {

    @Test
    @Config(qualifiers = "en-rUS-w390dp-h2400dp")
    fun darkFullPaywallEnglish() {
        val bitmap = capture(feature = null, name = "paywall-full-en.png")
        assertMidnight(bitmap)
    }

    @Test
    @Config(qualifiers = "ru-rRU-w390dp-h2400dp")
    fun darkFullPaywallRussian() {
        val bitmap = capture(feature = null, name = "paywall-full-ru.png")
        assertMidnight(bitmap)
    }

    @Test
    @Config(qualifiers = "en-rUS-w390dp-h2000dp")
    fun darkShortPaywallEnglish() {
        val bitmap = capture(feature = PremiumFeature.WEEKLY_GOAL, name = "paywall-short-en.png")
        assertMidnight(bitmap)
    }

    @Test
    @Config(qualifiers = "ru-rRU-w390dp-h2000dp")
    fun darkShortPaywallRussian() {
        val bitmap = capture(feature = PremiumFeature.EXPORT, name = "paywall-short-ru.png")
        assertMidnight(bitmap)
    }

    private fun assertMidnight(bitmap: Bitmap) {
        val pixel = bitmap.getPixel(bitmap.width - 3, 72)
        assertTrue(
            "hero should be midnight navy, was ${Integer.toHexString(pixel)}",
            Color.blue(pixel) >= 48 &&
                Color.blue(pixel) > Color.red(pixel) &&
                Color.blue(pixel) > Color.green(pixel) &&
                Color.red(pixel) < 80 &&
                Color.green(pixel) < 80,
        )
    }

    private fun capture(feature: PremiumFeature?, name: String): Bitmap {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent {
            TruckerLoadTheme(darkTheme = true, dynamicColor = false, reduceMotion = true) {
                PaywallScreen(feature = feature, onBack = {}, previewQuote = sampleOffer())
            }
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
        save(bitmap, name)
        assertTrue("screenshot $name should be a phone-width bitmap", bitmap.width in 300..1400)
        return bitmap
    }

    private fun sampleOffer() = PremiumOfferQuote(
        formattedPrice = "$4.99",
        includesFreeMonth = false,
        plans = listOf(
            PremiumPlanQuote(
                PremiumPlan.MONTHLY,
                "$4.99",
                PremiumPolicy.US_MONTHLY_PRICE_MICROS,
                "P14D",
                "USD",
            ),
            PremiumPlanQuote(
                PremiumPlan.YEARLY,
                "$49.99",
                PremiumPolicy.US_YEARLY_PRICE_MICROS,
                "P14D",
                "USD",
            ),
        ),
    )

    private fun save(bitmap: Bitmap, name: String) {
        listOf(File("/tmp"), File("/opt/cursor/artifacts")).forEach { dir ->
            runCatching {
                dir.mkdirs()
                FileOutputStream(File(dir, name)).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
            }
        }
    }
}
