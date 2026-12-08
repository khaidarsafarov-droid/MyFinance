package com.truckerload.data.premium

import android.content.SharedPreferences
import androidx.core.content.edit
import com.truckerload.domain.premium.PremiumPolicy

internal data class SubscriptionCacheRecord(
    val subscribed: Boolean,
    val checkedAtMs: Long,
    val pendingAcks: Set<String>,
    val signature: String?,
) {
    companion object {
        val EMPTY = SubscriptionCacheRecord(
            subscribed = false,
            checkedAtMs = 0L,
            pendingAcks = emptySet(),
            signature = null,
        )
    }
}

internal interface SubscriptionCacheSink {
    fun read(): SubscriptionCacheRecord
    fun write(record: SubscriptionCacheRecord)
}

/** Signs the offline cache. Plaintext prefs are trusted only when this matches. */
internal interface SubscriptionCacheSigner {
    fun sign(payload: String): String
    fun matches(payload: String, signature: String): Boolean
}

/**
 * Last Play answer and purchase tokens still waiting for acknowledge.
 *
 * [signer] is null while the prefs file itself is encrypted. When Keystore failed and the
 * file is plaintext, a matching signature is required so a paying driver keeps Premium
 * offline and a flipped flag does not.
 */
@Suppress("MaxLineLength")
internal class SubscriptionEntitlementCache(private val sink: SubscriptionCacheSink, private val signer: SubscriptionCacheSigner?) {
    fun readFresh(now: Long): Boolean {
        val record = trustedOrNull() ?: return false
        return PremiumPolicy.cachedEntitlement(now, record.checkedAtMs, record.subscribed)
    }

    fun checkedAtMs(): Long = trustedOrNull()?.checkedAtMs ?: 0L

    fun isFresh(now: Long): Boolean {
        val checkedAt = checkedAtMs()
        return checkedAt > 0L &&
            now - checkedAt in -PremiumPolicy.CACHE_CLOCK_SKEW_MS..PremiumPolicy.SUBSCRIPTION_CACHE_TTL_MS
    }

    fun save(subscribed: Boolean, now: Long) {
        val pending = trustedOrNull()?.pendingAcks.orEmpty()
        write(subscribed, now, pending)
    }

    fun pendingAcks(): Set<String> = trustedOrNull()?.pendingAcks.orEmpty()

    fun addPendingAck(token: String) {
        if (token.isBlank()) return
        val current = trustedOrNull()
        write(
            subscribed = current?.subscribed ?: false,
            checkedAtMs = current?.checkedAtMs ?: 0L,
            pending = current?.pendingAcks.orEmpty() + token,
        )
    }

    fun removePendingAck(token: String) {
        val current = trustedOrNull() ?: return
        write(current.subscribed, current.checkedAtMs, current.pendingAcks - token)
    }

    private fun write(subscribed: Boolean, checkedAtMs: Long, pending: Set<String>) {
        val draft = SubscriptionCacheRecord(subscribed, checkedAtMs, pending, signature = null)
        sink.write(draft.copy(signature = signer?.sign(payload(draft))))
    }

    private fun trustedOrNull(): SubscriptionCacheRecord? {
        val record = sink.read()
        val mac = signer
        val signature = record.signature
        val trusted = mac == null || (signature != null && mac.matches(payload(record), signature))
        return if (trusted) record else null
    }

    private fun payload(record: SubscriptionCacheRecord): String {
        val acks = record.pendingAcks.filter { it.isNotBlank() }.sorted().joinToString("\n")
        val flag = if (record.subscribed) "1" else "0"
        return "$flag|${record.checkedAtMs}|$acks"
    }
}

internal class SharedPrefsSubscriptionCache(private val prefs: SharedPreferences) : SubscriptionCacheSink {
    override fun read(): SubscriptionCacheRecord = SubscriptionCacheRecord(
        subscribed = prefs.getBoolean(KEY_SUBSCRIBED, false),
        checkedAtMs = prefs.getLong(KEY_CHECKED_AT, 0L),
        pendingAcks = prefs.getStringSet(KEY_PENDING_ACKS, emptySet()).orEmpty().toSet(),
        signature = prefs.getString(KEY_SIGNATURE, null),
    )

    override fun write(record: SubscriptionCacheRecord) {
        prefs.edit {
            putBoolean(KEY_SUBSCRIBED, record.subscribed)
            putLong(KEY_CHECKED_AT, record.checkedAtMs)
            putStringSet(KEY_PENDING_ACKS, HashSet(record.pendingAcks))
            putString(KEY_SIGNATURE, record.signature)
        }
    }

    private companion object {
        const val KEY_SUBSCRIBED = "is_subscribed"
        const val KEY_CHECKED_AT = "last_online_check_at"
        const val KEY_PENDING_ACKS = "pending_ack_tokens"
        const val KEY_SIGNATURE = "cache_sig"
    }
}
