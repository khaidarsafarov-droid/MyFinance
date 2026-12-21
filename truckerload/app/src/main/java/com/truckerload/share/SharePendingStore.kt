package com.truckerload.share

import android.content.Context
import androidx.core.content.edit
import com.truckerload.domain.share.InboundKind
import com.truckerload.domain.share.SmartFileConfidence
import com.truckerload.domain.share.SmartFileQuota
import com.truckerload.domain.share.SmartFileVerdict
import org.json.JSONObject

internal data class SharePending(
    val files: List<ShareKeptFile>,
    val verdict: SmartFileVerdict,
    val savedAtMs: Long,
    val autoFillArmed: Boolean,
)

/**
 * Holds a staged share while the paywall is open. Files stay for 24 hours so a
 * trial or subscription can resume Auto-fill without asking the driver to share again.
 */
internal class SharePendingStore(context: Context, private val nowMs: () -> Long = { System.currentTimeMillis() }) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun save(files: List<ShareKeptFile>, verdict: SmartFileVerdict, autoFillArmed: Boolean) {
        if (files.isEmpty()) return
        val json = JSONObject()
            .put("savedAt", nowMs())
            .put("armed", autoFillArmed)
            .put("kind", verdict.kind.name)
            .put("confidence", verdict.confidence.name)
            .put("files", ShareKeptFileCodec.encode(files))
        prefs.edit { putString(KEY, json.toString()) }
    }

    fun load(): SharePending? {
        val parsed = prefs.getString(KEY, null)?.let { raw ->
            runCatching { JSONObject(raw) }.getOrNull()
        }
        val savedAt = parsed?.optLong("savedAt", 0L) ?: 0L
        val files = parsed?.let { ShareKeptFileCodec.decode(it.optString("files")) }.orEmpty()
        val alive = parsed != null && SmartFileQuota.pendingAlive(savedAt, nowMs()) && files.isNotEmpty()
        if (!alive) {
            if (parsed != null) clear()
            return null
        }
        val kind = runCatching { InboundKind.valueOf(parsed!!.optString("kind")) }
            .getOrDefault(InboundKind.OTHER)
        val confidence = runCatching {
            SmartFileConfidence.valueOf(parsed.optString("confidence"))
        }.getOrDefault(SmartFileConfidence.LOW)
        return SharePending(
            files = files,
            verdict = SmartFileVerdict(kind = kind, confidence = confidence),
            savedAtMs = savedAt,
            autoFillArmed = parsed.optBoolean("armed", false),
        )
    }

    fun clear() {
        prefs.edit { remove(KEY) }
    }

    private companion object {
        const val PREFS = "truckerload_share_pending"
        const val KEY = "pending"
    }
}
