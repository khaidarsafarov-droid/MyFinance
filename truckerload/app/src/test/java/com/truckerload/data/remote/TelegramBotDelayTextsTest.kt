package com.truckerload.data.remote

import com.truckerload.R
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The bot profile texts and replies that state the real answer delay. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TelegramBotDelayTextsTest {

    @Test
    fun descriptions_appliedOnlyForTheCurrentRevisionAndToken() {
        val context = RuntimeEnvironment.getApplication()
        val token = "123456789:AA" + "x".repeat(35)
        val prefs = context.getSharedPreferences("telegram_sync", 0)
        prefs.edit().clear().commit()
        assertFalse(TelegramBotBranding.isDescriptionApplied(prefs, token))
        val fp = TelegramBotTokenFingerprint.of(token)
        prefs.edit().putString(TelegramBotBranding.KEY_DESCRIPTIONS, fp).commit()
        assertFalse(TelegramBotBranding.isDescriptionApplied(prefs, token))
        prefs.edit().putString(TelegramBotBranding.KEY_DESCRIPTIONS, TelegramBotBranding.descriptionsStamp(fp)).commit()
        assertTrue(TelegramBotBranding.isDescriptionApplied(prefs, token))
        assertFalse(TelegramBotBranding.isDescriptionApplied(prefs, "999:" + "y".repeat(35)))
    }

    @Test
    fun descriptions_retryWaitsAfterAFailure() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("telegram_sync", 0)
        prefs.edit().clear().commit()
        val now = 10_000_000_000L
        assertTrue(TelegramBotBranding.isDescriptionRetryAllowed(prefs, now))
        prefs.edit().putLong(TelegramBotBranding.KEY_DESCRIPTIONS_LAST_FAILURE_MS, now).commit()
        assertFalse(TelegramBotBranding.isDescriptionRetryAllowed(prefs, now + 1))
        val later = now + TelegramBotBranding.DESCRIPTIONS_RETRY_COOLDOWN_MS
        assertTrue(TelegramBotBranding.isDescriptionRetryAllowed(prefs, later))
    }

    @Test
    fun profileTexts_fitTelegramLimits_andStateTheRealDelay_inEveryLanguage() {
        val context = RuntimeEnvironment.getApplication()
        TelegramBotBranding.DESCRIPTION_LANGUAGES.forEach { code ->
            val short = TelegramBotBranding.localized(context, code, R.string.telegram_bot_short_description)
            val full = TelegramBotBranding.localized(context, code, R.string.telegram_bot_description)
            assertTrue("short[$code] ${short.length}", short.length in 1..TelegramBotBranding.SHORT_DESCRIPTION_MAX)
            assertTrue("full[$code] ${full.length}", full.length in 1..TelegramBotBranding.DESCRIPTION_MAX)
            // No promised 2-3 min in background any more.
            assertFalse("short[$code]", short.contains("2–3"))
            assertFalse("full[$code]", full.contains("2–3"))
        }
        val ruShort = TelegramBotBranding.localized(context, "ru", R.string.telegram_bot_short_description)
        assertTrue(ruShort.contains("Личный бот"))
        val defaultShort = TelegramBotBranding.localized(context, "", R.string.telegram_bot_short_description)
        assertTrue(defaultShort.contains("Personal"))
    }

    @Test
    fun botReplies_giveTheSameTimings_inEveryLanguage() {
        val context = RuntimeEnvironment.getApplication()
        TelegramBotBranding.DESCRIPTION_LANGUAGES.forEach { code ->
            listOf(R.string.sync_welcome, R.string.sync_help, R.string.sync_status).forEach { id ->
                val text = TelegramBotBranding.localized(context, code, id)
                assertFalse("[$code] ${text.take(30)}", text.contains("2–3"))
                assertTrue("[$code] ${text.take(30)}", text.contains("24"))
            }
            listOf(R.string.sync_welcome, R.string.sync_help).forEach { id ->
                assertTrue(TelegramBotBranding.localized(context, code, id).contains("24"))
            }
        }
    }

    @Test
    fun descriptionPayload_omitsTheLanguageForTheDefaultText() {
        val default = JSONObject(TelegramApi.descriptionPayload("description", "Hi", ""))
        assertFalse(default.has("language_code"))
        assertEquals("Hi", default.getString("description"))
        val ru = JSONObject(TelegramApi.descriptionPayload("short_description", "Привет", "ru"))
        assertEquals("ru", ru.getString("language_code"))
        assertEquals("Привет", ru.getString("short_description"))
    }
}
