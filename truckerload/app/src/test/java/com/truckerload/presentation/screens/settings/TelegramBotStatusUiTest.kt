package com.truckerload.presentation.screens.settings

import android.content.Context
import android.os.PowerManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.truckerload.R
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.theme.TruckerLoadTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ru-rRU-w390dp-h844dp")
class TelegramBotStatusUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun str(id: Int) = context.getString(id)

    @Test
    fun delayHint_collapsedByDefault_showsNoteAndLinkOnly() {
        composeRule.setContent {
            TruckerLoadTheme(darkTheme = true, dynamicColor = false, reduceMotion = true) {
                TelegramBotStatusBlock(TelegramBotState.ONLINE, 0L, true, false) {}
            }
        }
        composeRule.onNodeWithText(str(R.string.settings_telegram_delay_note)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.settings_telegram_delay_link)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.settings_telegram_delay_details)).assertDoesNotExist()
    }

    @Test
    fun expanded_showsReasonsAndTheBatteryButton() {
        shadowOf(context.getSystemService(PowerManager::class.java))
            .setIgnoringBatteryOptimizations(context.packageName, false)
        composeRule.setContent {
            TruckerLoadTheme(darkTheme = true, dynamicColor = false, reduceMotion = true) {
                TelegramBotStatusBlock(TelegramBotState.ONLINE, 0L, true, true) {}
            }
        }
        composeRule.onNodeWithText(str(R.string.settings_telegram_delay_details)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.settings_battery_button)).assertIsDisplayed()
    }

    @Test
    fun linkClick_togglesTheDetails() {
        composeRule.setContent {
            TruckerLoadTheme(darkTheme = true, dynamicColor = false, reduceMotion = true) {
                var expanded by remember { mutableStateOf(false) }
                TelegramBotStatusBlock(TelegramBotState.ONLINE, 0L, true, expanded) { expanded = !expanded }
            }
        }
        composeRule.onNodeWithText(str(R.string.settings_telegram_delay_link)).performClick()
        composeRule.onNodeWithText(str(R.string.settings_telegram_delay_details)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.settings_telegram_delay_link)).performClick()
        composeRule.onNodeWithText(str(R.string.settings_telegram_delay_details)).assertDoesNotExist()
    }

    @Test
    fun noKey_showsNoHintAndNoLastCheck() {
        composeRule.setContent {
            TruckerLoadTheme(darkTheme = true, dynamicColor = false, reduceMotion = true) {
                TelegramBotStatusBlock(TelegramBotState.NOT_CONNECTED, 0L, false, false) {}
            }
        }
        composeRule.onNodeWithText(str(R.string.settings_telegram_status_not_connected)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.settings_telegram_delay_link)).assertDoesNotExist()
        composeRule.onNodeWithText(str(R.string.settings_telegram_last_check_never)).assertDoesNotExist()
    }

    /** The battery screen is another activity: the button must update when the user comes back. */
    @Test
    fun batteryState_refreshesOnResume() {
        val power = context.getSystemService(PowerManager::class.java)
        shadowOf(power).setIgnoringBatteryOptimizations(context.packageName, false)
        composeRule.setContent {
            TruckerLoadTheme(darkTheme = true, dynamicColor = false, reduceMotion = true) {
                BatteryOptimizationContent(context = context, tc = LocalTruckColors.current)
            }
        }
        composeRule.onNodeWithText(str(R.string.settings_battery_button)).assertIsDisplayed()

        val scenario = composeRule.activityRule.scenario
        scenario.moveToState(Lifecycle.State.STARTED)
        // The user grants the exception in system settings, then returns to the app.
        shadowOf(power).setIgnoringBatteryOptimizations(context.packageName, true)
        scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()

        composeRule.onNodeWithText(str(R.string.settings_battery_ok)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.settings_battery_button)).assertDoesNotExist()
    }
}
