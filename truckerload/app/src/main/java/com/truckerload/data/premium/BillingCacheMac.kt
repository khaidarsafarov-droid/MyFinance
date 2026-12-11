package com.truckerload.data.premium

import android.content.Context
import androidx.security.crypto.MasterKey
import com.truckerload.data.local.DatabasePassphraseStore
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.atomic.AtomicReference
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * HMAC (or a keystore seal) for the plaintext subscription cache.
 *
 * The key is an existing Android Keystore key when one is already there — the same master
 * key SecurePreferences uses, or the room/telegram wrap keys. Nothing new is written into
 * the repo. If Keystore has no key, the room software-wrap bytes are reused, then a key
 * that stays stable for this process.
 */
internal object BillingCacheMac {
    fun signer(context: Context): SubscriptionCacheSigner {
        val fromKeystore = if (DatabasePassphraseStore.isRobolectric()) null else keystoreSigner()
        val fromFile = softwareWrapKey(context)?.let { HmacSha256Signer(it) }
        return fromKeystore ?: fromFile ?: HmacSha256Signer(processKey())
    }

    private fun keystoreSigner(): SubscriptionCacheSigner? {
        val store = runCatching {
            KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        }.getOrNull() ?: return null
        return aliases().firstNotNullOfOrNull { alias -> sealOrNull(store, alias) }
    }

    private fun sealOrNull(store: KeyStore, alias: String): SubscriptionCacheSigner? {
        val key = runCatching { store.getKey(alias, null) as? SecretKey }.getOrNull() ?: return null
        val signer = KeystoreAesSigner(key)
        return signer.takeIf { it.canSeal() }
    }

    private fun aliases(): List<String> = listOf(
        MasterKey.DEFAULT_MASTER_KEY_ALIAS,
        ROOM_WRAP_BG,
        ROOM_WRAP,
        TELEGRAM_WRAP_BG,
        TELEGRAM_WRAP,
    )

    private fun softwareWrapKey(context: Context): ByteArray? {
        val file = File(context.filesDir, SOFTWARE_WRAP_KEY)
        if (!file.isFile || file.length() != SOFTWARE_KEY_BYTES) return null
        return runCatching { file.readBytes() }.getOrNull()
    }

    private fun processKey(): ByteArray {
        processFallback.get()?.let { return it }
        val fresh = ByteArray(SOFTWARE_KEY_BYTES.toInt())
        SecureRandom().nextBytes(fresh)
        return if (processFallback.compareAndSet(null, fresh)) fresh else checkNotNull(processFallback.get())
    }

    private val processFallback = AtomicReference<ByteArray?>(null)

    private const val ANDROID_KEY_STORE = "AndroidKeyStore"
    private const val SOFTWARE_WRAP_KEY = "room-passphrases/robolectric-wrap.key"
    private const val SOFTWARE_KEY_BYTES = 32L
    private const val ROOM_WRAP = "truckerload_room_wrap"
    private const val ROOM_WRAP_BG = "truckerload_room_wrap_bg"
    private const val TELEGRAM_WRAP = "truckerload_telegram_token"
    private const val TELEGRAM_WRAP_BG = "truckerload_telegram_token_bg"
}

internal class HmacSha256Signer(key: ByteArray) : SubscriptionCacheSigner {
    private val keySpec = SecretKeySpec(key, HMAC)

    override fun sign(payload: String): String {
        val mac = Mac.getInstance(HMAC)
        mac.init(keySpec)
        return mac.doFinal(payload.toByteArray(Charsets.UTF_8)).toHex()
    }

    override fun matches(payload: String, signature: String): Boolean {
        val expected = sign(payload)
        return MessageDigest.isEqual(
            expected.toByteArray(Charsets.UTF_8),
            signature.toByteArray(Charsets.UTF_8),
        )
    }

    private fun ByteArray.toHex(): String = joinToString(separator = "") { byte -> "%02x".format(byte) }

    private companion object {
        const val HMAC = "HmacSHA256"
    }
}

internal class KeystoreAesSigner(private val key: SecretKey) : SubscriptionCacheSigner {
    fun canSeal(): Boolean = runCatching { matches(PROBE, sign(PROBE)) }.getOrDefault(false)

    override fun sign(payload: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val body = cipher.doFinal(payload.toByteArray(Charsets.UTF_8))
        return base64(cipher.iv) + "." + base64(body)
    }

    override fun matches(payload: String, signature: String): Boolean {
        val parts = signature.split('.', limit = 2)
        if (parts.size != 2) return false
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, base64Decode(parts[0])))
            val plain = cipher.doFinal(base64Decode(parts[1]))
            MessageDigest.isEqual(plain, payload.toByteArray(Charsets.UTF_8))
        }.getOrDefault(false)
    }

    private fun base64(bytes: ByteArray): String = Base64.getEncoder().withoutPadding().encodeToString(bytes)

    private fun base64Decode(text: String): ByteArray = Base64.getDecoder().decode(text)

    private companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_BITS = 128
        const val PROBE = "truckorig-billing-cache"
    }
}
