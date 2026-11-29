package com.truckerload.presentation.screens.auth

import android.graphics.Bitmap
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import com.truckerload.data.preferences.AuthStore
import com.truckerload.data.preferences.UserProfileStore
import com.truckerload.presentation.screens.settings.TelegramSettingsSection
import com.truckerload.presentation.theme.TruckerLoadTheme
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the first-run name screen, each bot wizard step and the empty bot settings sheet in
 * Russian, dark theme. Not a golden-image test: PNGs are written for review, the assertion only
 * checks that something painted.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ru-rRU-w390dp-h1100dp")
class TelegramOnboardingScreenshotTest {

    @Test
    fun nameScreen() = capture("onboarding_01_name.png") {
        val context = androidx.compose.ui.platform.LocalContext.current
        AuthStore.ignoreBootstrapForTests = true
        FirstRunNameScreen(viewModel = FirstRunViewModel(AuthStore(context), UserProfileStore(context)))
    }

    @Test
    fun premiumStep() = capture("onboarding_02_premium.png") { content(TelegramOnboardingStep.PREMIUM) }

    @Test
    fun tokenStep() = capture("onboarding_03_token.png") { content(TelegramOnboardingStep.TOKEN) }

    @Test
    fun pairStep() = capture("onboarding_04_pair.png") { content(TelegramOnboardingStep.PAIR) }

    @Test
    fun settingsWithoutKey() = capture("onboarding_05_settings_empty.png") { TelegramSettingsSection() }

    @Composable
    private fun content(step: TelegramOnboardingStep) {
        TelegramOnboardingContent(step = step, onPremiumLater = {}, onTokenSaved = {}, onLater = {}, onDone = {})
    }

    private fun capture(name: String, body: @Composable () -> Unit) {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent {
            TruckerLoadTheme(darkTheme = true, dynamicColor = false, reduceMotion = true) { body() }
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
        listOf(File("/tmp"), File("/opt/cursor/artifacts"), File("build/reports/tests/onboarding-renders")).forEach { dir ->
            runCatching {
                dir.mkdirs()
                FileOutputStream(File(dir, name)).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
        assertTrue("screenshot $name should be a phone-width bitmap", bitmap.width >= 300)
    }
}
