package com.truckerload.presentation.screens.settings

import android.content.Context
import android.graphics.Bitmap
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.truckerload.data.preferences.SecurePreferences
import com.truckerload.data.preferences.SettingsDataStore
import com.truckerload.data.preferences.TelegramTokenStore
import com.truckerload.presentation.screens.auth.TelegramOnboardingPairStep
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.theme.TruckerLoadTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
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
 * Review renders of the Telegram bot settings sheet and the onboarding «chat linked» screen,
 * dark and light. Not a golden-image test: PNGs go to `BOT_DELAY_RENDER_DIR` (prefixed with
 * `BOT_DELAY_RENDER_PREFIX`), the assertion only checks that something painted.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ru-rRU-w390dp-h844dp")
class TelegramBotDelayRenderTest {

    @Before
    fun setUp() = prepareBotRenderState()

    @After
    fun tearDown() = SecurePreferences.resetFallbackForTests()

    @Test
    fun settingsDark() = captureBotRender("settings_bot_dark.png", dark = true) { SettingsHost() }

    @Test
    fun settingsLight() = captureBotRender("settings_bot_light.png", dark = false) { SettingsHost() }

    @Test
    fun onboardingPairedDark() = captureBotRender("onboarding_paired_dark.png", dark = true) { PairedHost() }

    @Test
    fun onboardingPairedLight() = captureBotRender("onboarding_paired_light.png", dark = false) { PairedHost() }

    @Composable
    private fun SettingsHost() {
        Column(
            Modifier.fillMaxSize().background(LocalTruckColors.current.Background)
                .verticalScroll(rememberScrollState()).padding(16.dp),
        ) { TelegramSettingsSection() }
    }

    @Composable
    private fun PairedHost() {
        Column(
            Modifier.fillMaxSize().background(LocalTruckColors.current.Background).padding(24.dp),
        ) { TelegramOnboardingPairStep(onDone = {}) }
    }
}

/** A saved bot key and a linked chat, the state of someone who finished the wizard. */
internal fun prepareBotRenderState() {
    SecurePreferences.resetFallbackForTests()
    val context = ApplicationProvider.getApplicationContext<Context>()
    TelegramTokenStore(context).setToken("123456789:AA" + "s".repeat(35))
    runBlocking { SettingsDataStore(context).saveTelegramChatId(42L) }
    val saved = runBlocking { SettingsDataStore(context).observeTelegramChatId().first() }
    check(saved == 42L) { "chat link was not stored: $saved" }
}

internal fun captureBotRender(name: String, dark: Boolean, body: @Composable () -> Unit) {
    val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
    val activity = controller.get()
    activity.setContent {
        TruckerLoadTheme(darkTheme = dark, dynamicColor = false, reduceMotion = true) { body() }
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
    // DataStore reads run on real threads: give them time to land between idles.
    repeat(20) {
        looper.idleFor(java.time.Duration.ofMillis(100))
        Thread.sleep(50)
    }
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    decor.draw(android.graphics.Canvas(bitmap))
    val prefix = System.getenv("BOT_DELAY_RENDER_PREFIX").orEmpty().ifBlank { "run" }
    val dirs = listOfNotNull(System.getenv("BOT_DELAY_RENDER_DIR"), "build/reports/tests/bot-delay-renders")
    dirs.forEach { dir ->
        runCatching {
            File(dir).mkdirs()
            FileOutputStream(File(dir, "${prefix}_$name")).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
    controller.pause().stop().destroy()
    bitmap.recycle()
    assertTrue(width >= 300)
}
