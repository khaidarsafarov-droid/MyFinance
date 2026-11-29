package com.truckerload.data.remote

import com.truckerload.R
import com.truckerload.utils.BrandConstants
import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TelegramBotBrandingTest {

    @Test
    fun displayName_isTruckoRig() {
        assertEquals("TruckoRig", TelegramBotBranding.DISPLAY_NAME)
        assertEquals("TruckoRig", BrandConstants.DISPLAY_NAME)
    }

    @Test
    fun nameStamp_tiesFingerprintToBrand() {
        val token = "123456789:AA" + "x".repeat(35)
        val fp = TelegramBotTokenFingerprint.of(token)
        val stamp = TelegramBotBranding.nameStamp(fp)
        assertTrue(stamp.startsWith("$fp:"))
        assertTrue(stamp.endsWith("TruckoRig"))
    }

    @Test
    fun isNameApplied_falseUntilStampStored() {
        val context = RuntimeEnvironment.getApplication()
        val token = "123456789:AA" + "x".repeat(35)
        val prefs = context.getSharedPreferences("telegram_sync", 0)
        prefs.edit().clear().commit()
        assertFalse(TelegramBotBranding.isNameApplied(prefs, token))
        assertFalse(TelegramBotBranding.isPhotoApplied(prefs, token))
        val fp = TelegramBotTokenFingerprint.of(token)
        prefs.edit()
            .putString(TelegramBotBranding.KEY_NAME, TelegramBotBranding.nameStamp(fp))
            .putString(TelegramBotBranding.KEY_PHOTO, fp)
            .commit()
        assertTrue(TelegramBotBranding.isNameApplied(prefs, token))
        // Bare fingerprint is the pre-Midnight stamp; the photo must upload again.
        assertFalse(TelegramBotBranding.isPhotoApplied(prefs, token))
        prefs.edit()
            .putString(TelegramBotBranding.KEY_PHOTO, TelegramBotBranding.photoStamp(fp))
            .commit()
        assertTrue(TelegramBotBranding.isPhotoApplied(prefs, token))
    }

    @Test
    fun tokenActivator_appliesBrandingOnSave() {
        val src = readMain("data/remote/TelegramTokenActivator.kt")
        assertTrue(src.contains("TelegramBotBranding.apply"))
        assertTrue(src.contains("forceName = true"))
    }

    @Test
    fun pollerAndWorker_retryBranding() {
        val fgs = readMain("sync/TelegramBotForegroundService.kt")
        val worker = readMain("sync/TelegramSyncWorker.kt")
        assertTrue(fgs.contains("TelegramBotBranding.apply"))
        assertTrue(worker.contains("TelegramBotBranding.apply"))
    }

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
            assertTrue("short[$code]", short.contains("2–3"))
            assertTrue("full[$code]", full.contains("2–3"))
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
                assertTrue("[$code] ${text.take(30)}", text.contains("2–3"))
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

    private fun readMain(relativePath: String): String {
        val candidates = listOf(
            File("src/main/java/com/truckerload/$relativePath"),
            File("app/src/main/java/com/truckerload/$relativePath"),
            File("../app/src/main/java/com/truckerload/$relativePath"),
        )
        return candidates.firstOrNull(File::isFile)?.readText()
            ?: error("Source not found: $relativePath")
    }
}

class TelegramApiBrandingPayloadTest {

    @Test
    fun setMyNamePayload_isTruckoRigWithoutLanguageOverride() {
        val obj = JSONObject(TelegramApi.setMyNamePayload(BrandConstants.DISPLAY_NAME))
        assertEquals("TruckoRig", obj.getString("name"))
        assertFalse(obj.has("language_code"))
    }

    @Test
    fun requireTelegramOk_rejectsOkFalseEvenOnHttp200() {
        try {
            TelegramApi.requireTelegramOk(
                "setMyName",
                200,
                """{"ok":false,"description":"BOT_NAME_INVALID"}""",
            )
            org.junit.Assert.fail("expected failure")
        } catch (e: Exception) {
            assertTrue(e.message!!.contains("BOT_NAME_INVALID"))
        }
    }

    @Test
    fun requireTelegramOk_acceptsOkTrue() {
        TelegramApi.requireTelegramOk("setMyName", 200, """{"ok":true,"result":true}""")
    }
}
