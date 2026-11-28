package com.truckerload.data.local

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.UserNotAuthenticatedException
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * A random 256-bit database passphrase. Only the AES-GCM wrapping of that
 * passphrase is written to disk. On a device the wrapping key stays inside
 * the Android Keystore.
 *
 * The key is not bound to fingerprint or PIN. [KeyGenParameterSpec.Builder.setUserAuthenticationRequired]
 * would permanently invalidate the key if the lock screen changes, and Room
 * opens this database at startup and from background workers with no auth
 * prompt. Either outcome locks an existing journal. See docs/SECURITY.md.
 *
 * Wraps are written with a background key (no unlocked-device requirement) so
 * WorkManager, alarms and widgets can open the journal while the screen is
 * locked. Older Android 15 installs wrapped with an unlocked-device-only key;
 * those wraps are re-wrapped on the first successful read (see
 * [WrappedSecretFile]). The old key and a copy of the old wrap are kept, so
 * the migration cannot lose the journal.
 */
internal class DatabasePassphraseStore(file: File, cipher: PassphraseCipher, deviceLocked: () -> Boolean = { false }) {
    private val secret = WrappedSecretFile(file, cipher, deviceLocked)

    fun readIfPresent(): ByteArray? = runCatching { secret.read() }.getOrNull()

    @Suppress("TooGenericExceptionCaught")
    fun getOrCreate(): ByteArray {
        if (secret.exists()) {
            return try {
                secret.read()
            } catch (locked: KeystoreLockedException) {
                throw locked
            } catch (error: Exception) {
                throw IllegalStateException(UNWRAP_FAILED, error)
            } ?: error(UNWRAP_FAILED)
        }
        val fresh = ByteArray(PASSPHRASE_BYTES)
        SecureRandom().nextBytes(fresh)
        secret.write(fresh)
        return fresh
    }

    companion object {
        const val PASSPHRASE_BYTES = 32
        private const val KEYSTORE_ALIAS = "truckerload_room_wrap"
        private const val UNWRAP_FAILED = "database passphrase wrap exists but could not be unwrapped"

        fun forDatabase(context: Context, databaseName: String): DatabasePassphraseStore {
            val file = File(context.filesDir, "room-passphrases/$databaseName.wrap")
            val cipher = if (isRobolectric()) {
                SoftwarePassphraseCipher.forFile(File(context.filesDir, "room-passphrases/robolectric-wrap.key"))
            } else {
                AndroidKeystorePassphraseCipher(KEYSTORE_ALIAS)
            }
            val app = context.applicationContext
            return DatabasePassphraseStore(file, cipher) { KeystoreLock.isDeviceLocked(app) }
        }

        fun isRobolectric(): Boolean = Build.FINGERPRINT.contains("robolectric", ignoreCase = true)
    }
}

/** A Keystore key cannot be used until the user unlocks the device. Callers retry later. */
class KeystoreLockedException(cause: Throwable) : IllegalStateException(KEYSTORE_LOCKED_MESSAGE, cause)

private const val KEYSTORE_LOCKED_MESSAGE = "Keystore key is unavailable while the device is locked"

internal object KeystoreLock {
    fun isDeviceLocked(context: Context): Boolean = runCatching {
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        keyguard?.isDeviceLocked == true
    }.getOrDefault(false)

    /** True when [error] or one of its causes is a Keystore lock or a [KeystoreLockedException]. */
    fun isLockFailure(error: Throwable?): Boolean {
        var current = error
        var depth = 0
        while (current != null && depth < MAX_CAUSE_DEPTH) {
            if (current is KeystoreLockedException || current is UserNotAuthenticatedException) return true
            current = current.cause
            depth++
        }
        return false
    }

    private const val MAX_CAUSE_DEPTH = 8
}

/**
 * One wrapped secret on disk (the database passphrase or a bot token).
 *
 * When [PassphraseCipher.needsRewrap] says the file still uses the old
 * unlocked-device-only key, a successful read re-wraps it with the background
 * key. The re-wrap is the only write, and it is guarded:
 * - it runs only after the old wrap decrypted, so the secret is known;
 * - the old wrap is first copied to `<file>.v1` and kept;
 * - the new wrap is decrypted and compared before it replaces the file, and the
 *   file is read back afterwards; on any mismatch the old wrap is restored;
 * - any failure leaves the old wrap in place and the read still succeeds.
 * If the new wrap ever fails to decrypt, the `.v1` copy is used instead.
 */
internal class WrappedSecretFile(
    private val file: File,
    private val cipher: PassphraseCipher,
    private val isDeviceLocked: () -> Boolean = { false },
) {
    private val legacyCopy = File(file.path + LEGACY_SUFFIX)

    fun exists(): Boolean = file.exists() && file.length() > 0L

    /** Null when nothing is stored. Throws when a stored wrap cannot be decrypted. */
    @Suppress("TooGenericExceptionCaught")
    fun read(): ByteArray? {
        if (!exists()) return null
        val raw = file.readBytes()
        val plain = try {
            cipher.unwrap(raw)
        } catch (error: Exception) {
            recoverFromLegacyCopy() ?: throw lockAware(error)
        }
        if (cipher.needsRewrap(raw)) rewrap(raw, plain)
        return plain
    }

    private fun lockAware(error: Exception): Exception =
        if (KeystoreLock.isLockFailure(error) || isDeviceLocked()) KeystoreLockedException(error) else error

    fun write(plain: ByteArray) {
        synchronized(MIGRATION_LOCK) {
            writeAtomically(file, cipher.wrap(plain))
            legacyCopy.delete()
        }
    }

    fun delete() {
        synchronized(MIGRATION_LOCK) {
            file.delete()
            legacyCopy.delete()
        }
    }

    private fun recoverFromLegacyCopy(): ByteArray? {
        val legacy = legacyCopy.takeIf { it.hasContent() }?.readBytes() ?: return null
        val plain = runCatching { cipher.unwrap(legacy) }.getOrNull()
        if (plain != null) {
            Log.w(TAG, "Wrapped secret did not decrypt; recovered it from the pre-migration copy")
            rewrap(file.readBytesOrNull(), plain)
        }
        return plain
    }

    @Suppress("TooGenericExceptionCaught")
    private fun rewrap(expectedRaw: ByteArray?, plain: ByteArray) {
        synchronized(MIGRATION_LOCK) {
            val current = file.readBytesOrNull()
            // Another thread re-wrapped or replaced the file since this read.
            if (expectedRaw != null && (current == null || !current.contentEquals(expectedRaw))) return
            try {
                if (current != null && cipher.needsRewrap(current) && !legacyCopy.hasContent()) {
                    writeAtomically(legacyCopy, current)
                }
                val next = cipher.wrap(plain)
                check(cipher.unwrap(next).contentEquals(plain)) { "re-wrapped secret does not round-trip" }
                writeAtomically(file, next)
                check(fileHolds(plain)) { "re-wrapped secret did not read back" }
                Log.i(TAG, "Wrapped secret moved to the background Keystore key")
            } catch (error: Exception) {
                Log.w(TAG, "Re-wrap skipped; the existing wrap stays in use", error)
                if (current != null && !fileHolds(plain)) {
                    runCatching { writeAtomically(file, current) }
                }
            }
        }
    }

    private fun fileHolds(plain: ByteArray): Boolean =
        runCatching { cipher.unwrap(file.readBytes()).contentEquals(plain) }.getOrDefault(false)

    companion object {
        private const val TAG = "WrappedSecret"
        const val LEGACY_SUFFIX = ".v1"
        private val MIGRATION_LOCK = Any()

        fun writeAtomically(target: File, bytes: ByteArray) {
            target.parentFile?.mkdirs()
            val tmp = File(target.path + ".tmp")
            FileOutputStream(tmp).use { out ->
                out.write(bytes)
                out.flush()
                runCatching { out.fd.sync() }
            }
            if (!tmp.renameTo(target)) {
                target.writeBytes(bytes)
                tmp.delete()
            }
        }

        private fun File.readBytesOrNull(): ByteArray? = takeIf { it.exists() }?.readBytes()

        private fun File.hasContent(): Boolean = exists() && length() > 0L
    }
}

internal interface PassphraseCipher {
    fun wrap(plain: ByteArray): ByteArray
    fun unwrap(wrapped: ByteArray): ByteArray

    /** True when [wrapped] decrypts but should be re-wrapped with the current key. */
    fun needsRewrap(wrapped: ByteArray): Boolean = false
}

/** AES-GCM with a caller-supplied key. Tests use this to prove wrap/unwrap without Keystore. */
internal class AesGcmPassphraseCipher(
    private val key: SecretKey,
) : PassphraseCipher {
    override fun wrap(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val body = cipher.doFinal(plain)
        return byteArrayOf(VERSION) + iv + body
    }

    override fun unwrap(wrapped: ByteArray): ByteArray {
        require(wrapped.size > 1 + IV_BYTES && wrapped[0] == VERSION) { "wrapped passphrase is corrupt" }
        val iv = wrapped.copyOfRange(1, 1 + IV_BYTES)
        val body = wrapped.copyOfRange(1 + IV_BYTES, wrapped.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        return cipher.doFinal(body)
    }

    companion object {
        private const val VERSION: Byte = 1
        private const val IV_BYTES = 12
        private const val TAG_BITS = 128
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}

/**
 * Format byte 2 + AES-GCM under the background key. Older wraps (format byte 1,
 * plain [AesGcmPassphraseCipher] output) are still read with the legacy key.
 * Keys are looked up, never regenerated, when decrypting.
 */
internal class BackgroundKeyPassphraseCipher(
    private val legacyKey: () -> SecretKey?,
    private val backgroundKey: () -> SecretKey?,
    private val createBackgroundKey: () -> SecretKey,
    private val rewrapLegacy: () -> Boolean,
) : PassphraseCipher {
    override fun wrap(plain: ByteArray): ByteArray =
        byteArrayOf(FORMAT_BACKGROUND) + AesGcmPassphraseCipher(createBackgroundKey()).wrap(plain)

    override fun unwrap(wrapped: ByteArray): ByteArray {
        require(wrapped.isNotEmpty()) { "wrapped passphrase is empty" }
        return if (wrapped[0] == FORMAT_BACKGROUND) {
            val key = backgroundKey() ?: throw GeneralSecurityException("background wrap key is missing")
            AesGcmPassphraseCipher(key).unwrap(wrapped.copyOfRange(1, wrapped.size))
        } else {
            val key = legacyKey() ?: throw GeneralSecurityException("legacy wrap key is missing")
            AesGcmPassphraseCipher(key).unwrap(wrapped)
        }
    }

    override fun needsRewrap(wrapped: ByteArray): Boolean {
        if (wrapped.isEmpty() || wrapped[0] == FORMAT_BACKGROUND) return false
        return rewrapLegacy()
    }

    companion object {
        const val FORMAT_BACKGROUND: Byte = 2
    }
}

/**
 * Keystore-backed wrap. `<alias>` is the original key; on Android 15+ it may
 * require an unlocked device. `<alias>_bg` is the background key used for every
 * new wrap. Neither key is deleted or regenerated once it exists.
 *
 * Only wraps on Android 15+ are re-wrapped: older versions never created the
 * unlocked-device-only key, so their wraps already work in the background.
 */
internal class AndroidKeystorePassphraseCipher(
    private val alias: String,
) : PassphraseCipher {
    private val backgroundAlias = alias + BACKGROUND_SUFFIX
    private val keyStore: KeyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
    private val delegate = BackgroundKeyPassphraseCipher(
        legacyKey = { existingKey(alias) },
        backgroundKey = { existingKey(backgroundAlias) },
        createBackgroundKey = { backgroundKey() },
        rewrapLegacy = { Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM },
    )

    override fun wrap(plain: ByteArray): ByteArray = delegate.wrap(plain)

    override fun unwrap(wrapped: ByteArray): ByteArray = delegate.unwrap(wrapped)

    override fun needsRewrap(wrapped: ByteArray): Boolean = delegate.needsRewrap(wrapped)

    private fun existingKey(target: String): SecretKey? {
        synchronized(KEY_LOCK) { return keyStore.getKey(target, null) as? SecretKey }
    }

    /** Generated once, without setUnlockedDeviceRequired, so it works on a locked screen. */
    private fun backgroundKey(): SecretKey = synchronized(KEY_LOCK) {
        (keyStore.getKey(backgroundAlias, null) as? SecretKey)?.let { return it }
        val builder = KeyGenParameterSpec.Builder(
            backgroundAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_BITS)
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
        generator.init(builder.build())
        generator.generateKey()
    }

    companion object {
        private const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val BACKGROUND_SUFFIX = "_bg"
        private const val KEY_BITS = 256

        /** Two stores share an alias (one per database); a second generateKey would replace the key. */
        private val KEY_LOCK = Any()
    }
}

/** Robolectric has no Android Keystore. The wrapping key stays in the test process files. */
internal class SoftwarePassphraseCipher private constructor(
    key: SecretKey,
) : PassphraseCipher by AesGcmPassphraseCipher(key) {
    companion object {
        fun forFile(keyFile: File): SoftwarePassphraseCipher {
            val bytes = if (keyFile.exists() && keyFile.length() == 32L) {
                keyFile.readBytes()
            } else {
                ByteArray(32).also { SecureRandom().nextBytes(it) }.also { fresh ->
                    keyFile.parentFile?.mkdirs()
                    keyFile.writeBytes(fresh)
                }
            }
            return SoftwarePassphraseCipher(javax.crypto.spec.SecretKeySpec(bytes, "AES"))
        }
    }
}
