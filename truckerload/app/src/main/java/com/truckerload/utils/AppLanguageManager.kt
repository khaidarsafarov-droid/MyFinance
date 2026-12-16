package com.truckerload.utils

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import java.util.Locale

data class LanguageItem(
    val code: String,
    val nativeName: String,
)

/**
 * Per-app language via AndroidX [AppCompatDelegate.setApplicationLocales].
 * Persistence is AppCompat `autoStoreLocales` (API 24–32) / LocaleManager (API 33+).
 */
object AppLanguageManager {

    const val DEFAULT_LANGUAGE_CODE = "en"

    /** "Follow the phone" choice; same tag iOS writes ("system"). */
    const val SYSTEM_CODE = "system"

    private val supported = listOf(
        LanguageItem(code = "en", nativeName = "English"),
        LanguageItem(code = "ru", nativeName = "Русский"),
        LanguageItem(code = "es", nativeName = "Español"),
        LanguageItem(code = "fr", nativeName = "Français"),
    )

    private val supportedCodes = supported.map { it.code }.toSet()

    fun getSupportedLanguages(): List<LanguageItem> = supported

    fun getCurrentLanguageCode(): String {
        val appLocales = AppCompatDelegate.getApplicationLocales()
        val applicationLanguage = if (appLocales.isEmpty) {
            null
        } else {
            appLocales[0]?.language
        }
        return resolveLanguageCode(
            applicationLanguage = applicationLanguage,
            systemLanguage = Locale.getDefault().language,
        )
    }

    /** True when no in-app language is set, so the app follows the phone's language. */
    fun isFollowingSystem(): Boolean = AppCompatDelegate.getApplicationLocales().isEmpty

    fun isSystemCode(code: String): Boolean = code.trim().equals(SYSTEM_CODE, ignoreCase = true)

    fun setLanguage(code: String) {
        val current = AppCompatDelegate.getApplicationLocales()
        if (isSystemCode(code)) {
            if (!current.isEmpty) AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
            return
        }
        val resolved = canonicalize(code)
        if (!current.isEmpty && current[0]?.language == resolved) return
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(resolved))
    }

    fun isRtl(): Boolean = isRtlLanguage(getCurrentLanguageCode())

    fun isRtlLanguage(code: String): Boolean {
        val language = code.lowercase(Locale.US)
            .substringBefore('-')
            .substringBefore('_')
            .trim()
        return language == "ar"
    }

    fun canonicalize(code: String): String {
        val language = code.lowercase(Locale.US)
            .substringBefore('-')
            .substringBefore('_')
            .trim()
        return if (language in supportedCodes) language else DEFAULT_LANGUAGE_CODE
    }

    fun resolveLanguageCode(applicationLanguage: String?, systemLanguage: String): String {
        val app = applicationLanguage?.trim().orEmpty()
        if (app.isNotEmpty()) return canonicalize(app)
        return canonicalize(systemLanguage)
    }

    /**
     * Restore a previously saved in-app choice when AppCompat has no locales yet.
     * Leaves the list empty on first launch so the system language is used.
     */
    fun migrateLegacyIfNeeded(storedTag: String?) {
        if (!AppCompatDelegate.getApplicationLocales().isEmpty) return
        val tag = storedTag?.trim().orEmpty()
        if (tag.isEmpty() || isSystemCode(tag)) return
        setLanguage(tag)
    }
}
