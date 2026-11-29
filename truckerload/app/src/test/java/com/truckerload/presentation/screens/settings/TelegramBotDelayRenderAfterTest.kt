package com.truckerload.presentation.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.truckerload.data.preferences.SecurePreferences
import com.truckerload.presentation.screens.auth.TelegramOnboardingPairStep
import com.truckerload.presentation.theme.BentoGlassSection
import com.truckerload.presentation.theme.LocalTruckColors
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Renders of the new hint, expanded and collapsed, every honest state, and long-text fits (FR). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ru-rRU-w390dp-h844dp")
class TelegramBotDelayRenderAfterTest {

    @Before
    fun setUp() = prepareBotRenderState()

    @After
    fun tearDown() = SecurePreferences.resetFallbackForTests()

    @Test
    fun settingsExpandedDark() = captureBotRender("settings_bot_expanded_dark.png", true) { Settings(true) }

    @Test
    fun settingsExpandedLight() = captureBotRender("settings_bot_expanded_light.png", false) { Settings(true) }

    @Test
    fun statesDark() = captureBotRender("states_dark.png", true) { States() }

    @Test
    fun statesLight() = captureBotRender("states_light.png", false) { States() }

    @Test
    fun connectedExpandedDark() = captureBotRender("connected_expanded_dark.png", true) { States(true, TelegramBotState.ONLINE) }

    @Test
    fun connectedExpandedLight() = captureBotRender("connected_expanded_light.png", false) { States(true, TelegramBotState.ONLINE) }

    @Test
    @Config(qualifiers = "fr-rFR-w390dp-h844dp")
    fun offlineExpandedFrDark() = captureBotRender("fr_offline_expanded_dark.png", true) { States(true, TelegramBotState.OFFLINE) }

    @Test
    @Config(qualifiers = "fr-rFR-w390dp-h844dp")
    fun onboardingPairedFrDark() = captureBotRender("fr_onboarding_paired_dark.png", true) { Paired() }

    @Composable
    private fun Paired() {
        Column(Modifier.fillMaxSize().background(LocalTruckColors.current.Background).padding(24.dp)) {
            TelegramOnboardingPairStep(onDone = {})
        }
    }

    @Composable
    private fun Settings(expanded: Boolean) {
        Column(
            Modifier.fillMaxSize().background(LocalTruckColors.current.Background)
                .verticalScroll(rememberScrollState()).padding(16.dp),
        ) { TelegramSettingsSection(initiallyDelayExpanded = expanded) }
    }

    @Composable
    private fun States(expanded: Boolean = false, only: TelegramBotState? = null) {
        val now = System.currentTimeMillis()
        Column(
            Modifier.fillMaxSize().background(LocalTruckColors.current.Background)
                .verticalScroll(rememberScrollState()).padding(16.dp),
        ) {
            TelegramBotState.entries.filter { only == null || it == only }.forEach { state ->
                BentoGlassSection(title = "Telegram") {
                    TelegramBotStatusBlock(
                        state = state,
                        lastCheckMs = now - 3 * 60_000L,
                        showDelayHint = state != TelegramBotState.NOT_CONNECTED,
                        delayExpanded = expanded,
                        onToggleDelay = {},
                    )
                }
            }
        }
    }
}
