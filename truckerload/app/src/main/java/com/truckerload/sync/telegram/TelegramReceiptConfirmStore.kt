package com.truckerload.sync.telegram

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.truckerload.domain.ingest.ReceiptKind
import com.truckerload.domain.ingest.ReceiptPreview
import com.truckerload.utils.PaycheckSourceFiles
import org.json.JSONObject

class TelegramReceiptConfirmStore(
    private val prefs: SharedPreferences,
    private val context: Context? = null,
) {
    fun save(chatId: String, preview: ReceiptPreview) {
        synchronized(draftLock) {
            val previousPath = prefs.getString(key(chatId), null)?.let { raw ->
                runCatching { fromJson(JSONObject(raw)).sourceFilePath }.getOrNull()
            }
            if (!previousPath.isNullOrBlank() && previousPath != preview.sourceFilePath) {
                context?.let { PaycheckSourceFiles.delete(it, previousPath) }
            }
            prefs.edit(commit = true) {
                putString(key(chatId), toJson(preview).toString())
                putLong(timeKey(chatId), System.currentTimeMillis())
                remove(noticeKey(chatId))
            }
        }
    }

    fun load(chatId: String): ReceiptPreview? = (lookup(chatId) as? ReceiptDraftLookup.Ready)?.preview

    /**
     * Distinguishes a draft that aged out from one that is simply gone.
     * A missing draft must not be reported as expired: that is what spammed the
     * chat after a load was confirmed and the draft row had already been cleared.
     */
    internal fun lookup(chatId: String): ReceiptDraftLookup = synchronized(draftLock) {
        val savedAt = prefs.getLong(timeKey(chatId), 0L)
        val raw = prefs.getString(key(chatId), null)
        val agedOut = savedAt != 0L && System.currentTimeMillis() - savedAt > TTL_MS
        if (agedOut) {
            clearUnlocked(chatId, discardFile = true)
            ReceiptDraftLookup.Expired(savedAt)
        } else {
            val preview = raw?.let { runCatching { fromJson(JSONObject(it)) }.getOrNull() }
            if (preview == null) ReceiptDraftLookup.Missing else ReceiptDraftLookup.Ready(preview)
        }
    }

    /**
     * True the first time this chat's expired draft (identified by [savedAtMillis])
     * should be announced. Later taps on the same draft stay quiet.
     */
    internal fun claimExpiredNotice(chatId: String, savedAtMillis: Long): Boolean {
        if (savedAtMillis <= 0L) return false
        return synchronized(draftLock) {
            val key = noticeKey(chatId)
            val already = prefs.getLong(key, 0L) == savedAtMillis
            if (!already) prefs.edit(commit = true) { putLong(key, savedAtMillis) }
            !already
        }
    }

    /** Moves the draft's clock back past the TTL. */
    internal fun expireDraft(chatId: String) {
        synchronized(draftLock) {
            val savedAt = prefs.getLong(timeKey(chatId), 0L).takeIf { it > 0L }
                ?: System.currentTimeMillis()
            prefs.edit(commit = true) { putLong(timeKey(chatId), savedAt - (TTL_MS * 2)) }
        }
    }

    fun clear(chatId: String, discardFile: Boolean = false) {
        synchronized(draftLock) { clearUnlocked(chatId, discardFile) }
    }

    private fun clearUnlocked(chatId: String, discardFile: Boolean) {
        if (discardFile) discardStoredFile(chatId)
        prefs.edit {
            remove(key(chatId))
            remove(timeKey(chatId))
        }
    }

    private fun discardStoredFile(chatId: String) {
        val ctx = context ?: return
        val raw = prefs.getString(key(chatId), null) ?: return
        val path = runCatching { fromJson(JSONObject(raw)).sourceFilePath }.getOrNull()
        PaycheckSourceFiles.delete(ctx, path)
    }

    /** The open draft chat, when there is exactly one. Used if a button press has no chat id. */
    fun soleChatId(): String? {
        val chats = prefs.all.keys.mapNotNull { key ->
            when {
                key.startsWith(TIME_PREFIX) -> null
                key.startsWith(KEY_PREFIX) -> key.removePrefix(KEY_PREFIX).takeIf { it.isNotBlank() }
                else -> null
            }
        }.distinct()
        return chats.singleOrNull()
    }

    private fun key(chatId: String) = KEY_PREFIX + chatId
    private fun timeKey(chatId: String) = TIME_PREFIX + chatId
    private fun noticeKey(chatId: String) = NOTICE_PREFIX + chatId

    private fun toJson(preview: ReceiptPreview) = JSONObject().apply {
        put("kind", preview.kind.name)
        put("amount", preview.amount ?: JSONObject.NULL)
        put("gallons", preview.gallons ?: JSONObject.NULL)
        put("ppg", preview.pricePerGallon ?: JSONObject.NULL)
        put("date", preview.date ?: JSONObject.NULL)
        put("location", preview.location ?: JSONObject.NULL)
        put("vendor", preview.vendor ?: JSONObject.NULL)
        put("driver", preview.driverName ?: JSONObject.NULL)
        put("trip", preview.tripId ?: JSONObject.NULL)
        put("miles", preview.miles ?: JSONObject.NULL)
        put("pointA", preview.pointA ?: JSONObject.NULL)
        put("pointB", preview.pointB ?: JSONObject.NULL)
        put("text", preview.extractedText.take(12_000))
        put("highlight", preview.highlightToken ?: JSONObject.NULL)
        put("file", preview.sourceFileName ?: JSONObject.NULL)
        put("filePath", preview.sourceFilePath ?: JSONObject.NULL)
        put("msgDate", preview.messageDateSeconds ?: JSONObject.NULL)
        put("awaitAmt", preview.awaitingTypedAmount)
        put("gross", preview.grossAmount ?: JSONObject.NULL)
    }

    private fun fromJson(json: JSONObject) = ReceiptPreview(
        kind = runCatching { ReceiptKind.valueOf(json.optString("kind")) }
            .getOrDefault(ReceiptKind.UNKNOWN),
        amount = json.optDoubleOrNull("amount"),
        gallons = json.optDoubleOrNull("gallons"),
        pricePerGallon = json.optDoubleOrNull("ppg"),
        date = json.optStringOrNull("date"),
        location = json.optStringOrNull("location"),
        vendor = json.optStringOrNull("vendor"),
        driverName = json.optStringOrNull("driver"),
        tripId = json.optStringOrNull("trip"),
        miles = json.optDoubleOrNull("miles"),
        pointA = json.optStringOrNull("pointA"),
        pointB = json.optStringOrNull("pointB"),
        extractedText = json.optString("text"),
        highlightToken = json.optStringOrNull("highlight"),
        sourceFileName = json.optStringOrNull("file"),
        sourceFilePath = json.optStringOrNull("filePath"),
        messageDateSeconds = if (json.has("msgDate") && !json.isNull("msgDate")) {
            json.optLong("msgDate")
        } else {
            null
        },
        awaitingTypedAmount = json.optBoolean("awaitAmt", false),
        grossAmount = json.optDoubleOrNull("gross"),
    )

    private fun JSONObject.optStringOrNull(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

    private fun JSONObject.optDoubleOrNull(key: String): Double? {
        if (!has(key) || isNull(key)) return null
        val value = optDouble(key, Double.NaN)
        return value.takeIf { !it.isNaN() }
    }

    companion object {
        private const val TTL_MS = 30L * 60L * 1000L
        private const val KEY_PREFIX = "tg_receipt_"
        private const val TIME_PREFIX = "tg_receipt_at_"

        /** Not under [KEY_PREFIX]: soleChatId treats every tg_receipt_ key as a chat. */
        private const val NOTICE_PREFIX = "tg_expired_notice_"
        private val draftLock = Any()
    }
}
