package com.truckerload.data.preferences

import android.content.Context
import androidx.core.content.edit
import com.truckerload.BuildConfig
import com.truckerload.data.local.AndroidKeystorePassphraseCipher
import com.truckerload.data.local.DatabasePassphraseStore
import com.truckerload.data.local.KeystoreLock
import com.truckerload.data.local.PassphraseCipher
import com.truckerload.data.local.SoftwarePassphraseCipher
import com.truckerload.data.local.WrappedSecretFile
import java.io.File

/**
 * Bot token storage scoped per account. The token is AES-GCM wrapped with a key
 * that stays in the Android Keystore. A one-time read of the old
 * EncryptedSharedPreferences (and the older plaintext prefs) copies an existing
 * token so an update does not disconnect the bot.
 *
 * Reads on a locked screen throw [com.truckerload.data.local.KeystoreLockedException]
 * while the token still uses the old unlocked-device-only key; the first read
 * after unlock moves it to the background key (see [WrappedSecretFile]).
 */
class TelegramTokenStore(
    context: Context,
    userId: String? = AuthStore(context).currentUserIdOrNull(),
) {
    private val appContext = context.applicationContext
    private val resolvedUserId = userId?.trim()?.takeIf { it.isNotBlank() }
    private val storeName = prefsName(resolvedUserId)
    private val tokenFile = File(appContext.filesDir, "telegram-tokens/$storeName.bin")
    private val cipher: PassphraseCipher = cipherFor(appContext)
    private val secret = WrappedSecretFile(tokenFile, cipher) { KeystoreLock.isDeviceLocked(appContext) }

    fun getToken(): String {
        ensureMigrated()
        return readWrapped().trim()
    }

    fun setToken(token: String) {
        ensureMigrated()
        val trimmed = token.trim()
        if (trimmed.isBlank()) {
            secret.delete()
            return
        }
        writeWrapped(trimmed)
    }

    fun hasToken(): Boolean = getToken().isNotBlank()

    /**
     * True only when this account saved a token.
     * Unlike [hasToken], ignores the BuildConfig bootstrap fallback.
     */
    fun hasPersistedToken(): Boolean = getToken().isNotBlank()

    fun clearToken() {
        ensureMigrated()
        secret.delete()
    }

    /**
     * One-time bootstrap from local.properties → Keystore-wrapped file (dev builds only).
     * Does not overwrite a token the user already saved.
     */
    fun bootstrapFromBuildConfigIfEmpty() {
        if (getToken().isNotBlank()) return
        val fromBuild = BuildConfig.TELEGRAM_BOT_TOKEN.trim()
        if (fromBuild.isBlank()) return
        setToken(fromBuild)
    }

    /** @deprecated Use [bootstrapFromBuildConfigIfEmpty]; kept for call-site compatibility. */
    fun syncFromBuildConfig() = bootstrapFromBuildConfigIfEmpty()

    private fun ensureMigrated() {
        val meta = appContext.getSharedPreferences(META_PREFS, Context.MODE_PRIVATE)
        val flag = migratedFlag(storeName)
        if (meta.getBoolean(flag, false)) return
        when (val legacy = readLegacyTokenState()) {
            is LegacyToken.Found -> {
                writeWrapped(legacy.value)
                clearLegacyToken()
                meta.edit { putBoolean(flag, true) }
            }
            LegacyToken.Empty -> meta.edit { putBoolean(flag, true) }
            LegacyToken.Unreadable -> Unit
        }
    }

    private fun readLegacyTokenState(): LegacyToken {
        val names = buildList {
            add(storeName)
            if (storeName != LEGACY_SECURE) add(LEGACY_SECURE)
        }
        for (name in names) {
            if (!legacyStoreExists(appContext, name)) continue
            val prefs = try {
                SecurePreferences.open(appContext, name, secrets = true)
            } catch (_: SecureStorageUnavailableException) {
                return LegacyToken.Unreadable
            }
            val token = prefs.getString(KEY_TOKEN, null)?.trim().orEmpty()
            if (token.isNotBlank()) return LegacyToken.Found(token)
        }
        val plain = appContext.getSharedPreferences(LEGACY_PLAIN, Context.MODE_PRIVATE)
            .getString(KEY_TOKEN, null)
            ?.trim()
            .orEmpty()
        if (plain.isNotBlank()) return LegacyToken.Found(plain)
        return LegacyToken.Empty
    }

    private fun clearLegacyToken() {
        val names = buildList {
            add(storeName)
            if (storeName != LEGACY_SECURE) add(LEGACY_SECURE)
        }
        for (name in names) {
            if (!legacyStoreExists(appContext, name)) continue
            val prefs = try {
                SecurePreferences.open(appContext, name, secrets = true)
            } catch (_: SecureStorageUnavailableException) {
                continue
            }
            prefs.edit { remove(KEY_TOKEN) }
        }
        appContext.getSharedPreferences(LEGACY_PLAIN, Context.MODE_PRIVATE).edit {
            remove(KEY_TOKEN)
        }
    }

    private fun readWrapped(): String = secret.read()?.toString(Charsets.UTF_8).orEmpty()

    private fun writeWrapped(token: String) {
        secret.write(token.toByteArray(Charsets.UTF_8))
    }

    companion object {
        private sealed class LegacyToken {
            data class Found(val value: String) : LegacyToken()
            data object Empty : LegacyToken()
            data object Unreadable : LegacyToken()
        }

        private const val LEGACY_SECURE = "telegram_token_enc"
        private const val LEGACY_PLAIN = "telegram_token"
        private const val KEY_TOKEN = "bot_token"
        private const val META_PREFS = "truckerload_account_meta"
        private const val KEYSTORE_ALIAS = "truckerload_telegram_token"

        private fun prefsName(userId: String?): String =
            if (userId.isNullOrBlank()) LEGACY_SECURE
            else "telegram_token_enc_${AccountIds.sanitizeFilePart(userId)}"

        private fun migratedFlag(storeName: String): String = "keystore_token_migrated_$storeName"

        private fun cipherFor(context: Context): PassphraseCipher =
            if (DatabasePassphraseStore.isRobolectric()) {
                SoftwarePassphraseCipher.forFile(
                    File(context.filesDir, "telegram-tokens/robolectric-wrap.key"),
                )
            } else {
                AndroidKeystorePassphraseCipher(KEYSTORE_ALIAS)
            }

        private fun legacyStoreExists(context: Context, name: String): Boolean {
            val dir = File(context.applicationInfo.dataDir, "shared_prefs")
            return File(dir, "$name.xml").exists() ||
                File(dir, "${SecurePreferences.fallbackName(name)}.xml").exists()
        }

        fun forActiveUser(context: Context): TelegramTokenStore? {
            val userId = AuthStore(context).currentUserIdOrNull() ?: return null
            return TelegramTokenStore(context, userId)
        }
    }
}
