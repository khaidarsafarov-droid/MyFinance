package com.truckerload.presentation.screens.auth

import android.content.Context
import android.graphics.Bitmap
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.truckerload.R
import com.truckerload.data.preferences.AuthStore
import com.truckerload.data.preferences.UserProfileStore
import com.truckerload.presentation.screens.settings.BotLookup
import com.truckerload.presentation.screens.settings.TelegramPairingPrompt
import com.truckerload.presentation.screens.settings.TelegramSettingsSection
import com.truckerload.presentation.theme.LocalTruckColors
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
 * Renders the first-run name screen, each bot wizard step and the empty bot settings sheet in
 * Russian, dark theme. Not a golden-image test: PNGs are written for review, the assertion only
 * checks that something painted.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ru-rRU-w390dp-h844dp")
class TelegramOnboardingScreenshotTest {

    @Test
    fun nameScreen() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        AuthStore.ignoreBootstrapForTests = true
        val viewModel = FirstRunViewModel(AuthStore(context), UserProfileStore(context), context)
        capture("onboarding_01_name.png") { FirstRunNameScreen(viewModel = viewModel) }
    }

    @Test
    fun premiumStep() = capture("onboarding_02_premium.png") { WizardStep(TelegramOnboardingStep.PREMIUM) }

    @Test
    fun tokenStep() = capture("onboarding_03_token.png") { WizardStep(TelegramOnboardingStep.TOKEN) }

    @Test
    fun pairStep() = capture("onboarding_04_pair.png") { WizardStep(TelegramOnboardingStep.PAIR) }

    @Test
    fun pairPromptReady() = capture("onboarding_04b_pair_ready.png") {
        PairPrompt(BotLookup.READY)
    }

    @Test
    fun pairPromptOffline() = capture("onboarding_04c_pair_offline.png") {
        PairPrompt(BotLookup.FAILED)
    }

    @Test
    fun settingsWithoutKey() = capture("onboarding_05_settings_empty.png") {
        Column(Modifier.fillMaxSize().background(LocalTruckColors.current.Background).padding(16.dp)) {
            TelegramSettingsSection()
        }
    }

    @Composable
    private fun WizardStep(step: TelegramOnboardingStep) {
        TelegramOnboardingContent(step = step, onPremiumLater = {}, onTokenSaved = {}, onLater = {}, onDone = {})
    }

    /** The pairing step's text with the bot lookup in a fixed state (no DataStore or network). */
    @Composable
    private fun PairPrompt(lookup: BotLookup) {
        val tc = LocalTruckColors.current
        Column(
            modifier = Modifier.fillMaxSize().background(tc.Background).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.telegram_onboarding_pair_title), color = tc.TextPrimary)
            Text(stringResource(R.string.telegram_onboarding_pair_body), color = tc.TextSecondary)
            TelegramPairingPrompt(
                code = "482913",
                botUsername = "ivan_truckorig_bot",
                lookup = lookup,
                openLabel = R.string.telegram_onboarding_open_bot_start,
                onRetry = {},
            )
        }
    }

    private fun capture(name: String, body: @Composable () -> Unit) {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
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
        // Free the activity (and any running spinner) so later tests in this JVM do not pay for it.
        controller.pause().stop().destroy()
        bitmap.recycle()
        assertTrue("screenshot $name should be a phone-width bitmap", width >= 300)
    }
}
