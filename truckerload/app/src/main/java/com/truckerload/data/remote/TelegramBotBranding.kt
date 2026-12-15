package com.truckerload.data.remote

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.util.Log
import androidx.core.content.edit
import com.truckerload.R
import com.truckerload.utils.BrandConstants
import com.truckerload.utils.LogRedactor
import java.util.Locale

/**
 * Pushes TruckoRig name + app logo onto a BotFather bot via Bot API.
 * Called when the user saves a token, and again from the local poller if
 * the first attempt failed (photo changes are limited to once per 24h).
 */
object TelegramBotBranding {

    const val DISPLAY_NAME = BrandConstants.DISPLAY_NAME
    internal const val KEY_NAME = "bot_display_name_fp"
    internal const val KEY_PHOTO = "bot_profile_photo_fp"

    /** When the last profile-photo upload failed. Telegram allows one photo change a day. */
    internal const val KEY_PHOTO_LAST_FAILURE_MS = "bot_profile_photo_last_failure_ms"

    /** No new photo upload for this long after a failed one (no JPEG encode, no POST). */
    const val PHOTO_RETRY_COOLDOWN_MS = 24L * 60L * 60L * 1000L

    /**
     * Artwork revision mixed into the photo stamp only.
     * Existing installs stored the bare token fingerprint and will upload once more.
     */
    internal const val PHOTO_REVISION = "midnight-gold"

    internal const val KEY_DESCRIPTIONS = "bot_descriptions_fp"
    internal const val KEY_DESCRIPTIONS_LAST_FAILURE_MS = "bot_descriptions_last_failure_ms"

    /** Bump when the profile texts change so every bot gets the new ones once. */
    internal const val DESCRIPTIONS_REVISION = "honest-background-v2"

    /** After a failed push, wait this long before trying the profile texts again. */
    const val DESCRIPTIONS_RETRY_COOLDOWN_MS = 6L * 60L * 60L * 1000L

    /** Telegram caps: short description 120 chars, description 512. */
    const val SHORT_DESCRIPTION_MAX = 120
    const val DESCRIPTION_MAX = 512

    /** The default text (empty code) is English; the others show for users with that Telegram language. */
    internal val DESCRIPTION_LANGUAGES = listOf("", "ru", "es", "fr")

    fun photoStamp(tokenFp: String): String = "$tokenFp:$PHOTO_REVISION"

    /** Same file as the Telegram sync worker / FGS setup flags. */
    private const val PREFS_NAME = "telegram_sync"
    private const val TAG = "TelegramBotBrand"

    fun nameStamp(tokenFp: String, name: String = DISPLAY_NAME): String = "$tokenFp:$name"

    fun isNameApplied(prefs: SharedPreferences, token: String): Boolean =
        stored(prefs, KEY_NAME) == nameStamp(TelegramBotTokenFingerprint.of(token))

    fun isPhotoApplied(prefs: SharedPreferences, token: String): Boolean =
        stored(prefs, KEY_PHOTO) == photoStamp(TelegramBotTokenFingerprint.of(token))

    fun descriptionsStamp(tokenFp: String): String = "$tokenFp:$DESCRIPTIONS_REVISION"

    fun isDescriptionApplied(prefs: SharedPreferences, token: String): Boolean =
        stored(prefs, KEY_DESCRIPTIONS) == descriptionsStamp(TelegramBotTokenFingerprint.of(token))

    fun isPhotoAndDescriptionApplied(prefs: SharedPreferences, token: String): Boolean =
        isPhotoApplied(prefs, token) && isDescriptionApplied(prefs, token)

    /** False within [DESCRIPTIONS_RETRY_COOLDOWN_MS] after a failed push of the profile texts. */
    fun isDescriptionRetryAllowed(prefs: SharedPreferences, nowMillis: Long): Boolean {
        val lastFailure = prefs.getLong(KEY_DESCRIPTIONS_LAST_FAILURE_MS, 0L)
        if (lastFailure <= 0L || lastFailure > nowMillis) return true
        return nowMillis - lastFailure >= DESCRIPTIONS_RETRY_COOLDOWN_MS
    }

    /** The resource string in one language, whatever the app language is. Empty code: English. */
    internal fun localized(context: Context, languageCode: String, id: Int): String {
        val config = Configuration(context.resources.configuration).apply {
            setLocale(if (languageCode.isBlank()) Locale.ENGLISH else Locale.forLanguageTag(languageCode))
        }
        return context.createConfigurationContext(config).getString(id)
    }

    /** False within [PHOTO_RETRY_COOLDOWN_MS] after a failed photo upload. */
    fun isPhotoRetryAllowed(prefs: SharedPreferences, nowMillis: Long): Boolean {
        val lastFailure = prefs.getLong(KEY_PHOTO_LAST_FAILURE_MS, 0L)
        if (lastFailure <= 0L || lastFailure > nowMillis) return true
        return nowMillis - lastFailure >= PHOTO_RETRY_COOLDOWN_MS
    }

    suspend fun apply(context: Context, token: String, forceName: Boolean = false) {
        val now = System.currentTimeMillis()
        val trimmed = token.trim()
        if (trimmed.isBlank()) return
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val fp = TelegramBotTokenFingerprint.of(trimmed)
        val needName = forceName || !isNameApplied(prefs, trimmed)
        val needPhoto = !isPhotoApplied(prefs, trimmed) && isPhotoRetryAllowed(prefs, now)
        val needDescriptions = !isDescriptionApplied(prefs, trimmed) && isDescriptionRetryAllowed(prefs, now)
        if (!needName && !needPhoto && !needDescriptions) return
        val api = TelegramApi(trimmed)
        if (needName) {
            api.setMyName(DISPLAY_NAME)
                .onSuccess { prefs.edit { putString(KEY_NAME, nameStamp(fp)) } }
                .onFailure { e -> Log.w(TAG, "setMyName: ${LogRedactor.redact(e.message)}") }
        }
        if (needDescriptions) applyDescriptions(app, api, prefs, fp)
        if (needPhoto) uploadPhoto(app, api, prefs, fp, now)
    }

    /** Profile texts that state the real answer delay, in every language the app has. */
    private suspend fun applyDescriptions(app: Context, api: TelegramApi, prefs: SharedPreferences, fp: String) {
        var allOk = true
        for (code in DESCRIPTION_LANGUAGES) {
            val short = localized(app, code, R.string.telegram_bot_short_description)
            val full = localized(app, code, R.string.telegram_bot_description)
            api.setMyShortDescription(short, code).onFailure { e ->
                allOk = false
                Log.w(TAG, "setMyShortDescription: ${LogRedactor.redact(e.message)}")
            }
            api.setMyDescription(full, code).onFailure { e ->
                allOk = false
                Log.w(TAG, "setMyDescription: ${LogRedactor.redact(e.message)}")
            }
        }
        prefs.edit {
            if (allOk) {
                putString(KEY_DESCRIPTIONS, descriptionsStamp(fp))
                remove(KEY_DESCRIPTIONS_LAST_FAILURE_MS)
            } else {
                putLong(KEY_DESCRIPTIONS_LAST_FAILURE_MS, System.currentTimeMillis())
            }
        }
    }

    private suspend fun uploadPhoto(app: Context, api: TelegramApi, prefs: SharedPreferences, fp: String, now: Long) {
        val jpeg = TelegramBotLogoJpeg.encode(app) ?: return
        api.setMyProfilePhoto(jpeg)
            .onSuccess {
                prefs.edit {
                    putString(KEY_PHOTO, photoStamp(fp))
                    remove(KEY_PHOTO_LAST_FAILURE_MS)
                }
            }
            .onFailure { e ->
                prefs.edit { putLong(KEY_PHOTO_LAST_FAILURE_MS, now) }
                Log.w(TAG, "setMyProfilePhoto: ${LogRedactor.redact(e.message)}")
            }
    }

    private fun stored(prefs: SharedPreferences, key: String): String =
        prefs.all[key] as? String ?: ""
}
