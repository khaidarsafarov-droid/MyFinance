package com.truckerload.sync.telegram

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.truckerload.R
import com.truckerload.data.repository.DieselRepository
import com.truckerload.data.repository.PaycheckRepository
import com.truckerload.domain.ingest.ReceiptPreview
import org.json.JSONArray
import org.json.JSONObject

/**
 * A paycheck for a week that already has one is no longer blocked. The bot says the week is
 * taken and offers a "Save anyway" button; the pending paycheck is kept in prefs until tapped.
 */
internal class TelegramPaycheckDuplicate(private val context: Context, private val apiClient: TelegramApiClient) {
    suspend fun offer(chatId: String, weekNumber: Int, pending: PendingPaycheck, prefs: SharedPreferences) {
        PendingPaycheckStore(prefs).save(chatId, pending)
        apiClient.sendHtml(
            chatId = chatId,
            html = context.getString(R.string.sync_paycheck_exists, weekNumber),
            replyMarkup = JSONObject().put(
                "inline_keyboard",
                JSONArray().put(
                    JSONArray().put(
                        JSONObject()
                            .put("text", context.getString(R.string.sync_paycheck_save_anyway))
                            .put("callback_data", SAVE_ANYWAY),
                    ),
                ),
            ),
        )
    }

    /** Returns false when [data] is not the Save anyway button. */
    @Suppress("ReturnCount")
    suspend fun handleCallback(
        data: String,
        chatId: String,
        paycheckRepository: PaycheckRepository,
        dieselRepository: DieselRepository,
        prefs: SharedPreferences,
    ): Boolean {
        if (data != SAVE_ANYWAY) return false
        val store = PendingPaycheckStore(prefs)
        val pending = store.load(chatId)
        store.clear(chatId)
        if (pending == null) {
            apiClient.sendWithMenu(chatId, context.getString(R.string.sync_replace_expired))
            return true
        }
        val outcome = TelegramJournalIngest(paycheckRepository, dieselRepository).insertPaycheck(
            netAmount = pending.netAmount,
            grossAmount = pending.grossAmount,
            driverName = pending.driverName,
            weekStartDateHint = pending.weekStartDateHint,
            messageDateSeconds = pending.messageDateSeconds,
            rawText = pending.rawText,
            sourceFileName = pending.sourceFileName,
            sourceFilePath = pending.sourceFilePath,
            allowDuplicate = true,
        )
        val reply = when (outcome) {
            is TelegramJournalIngest.PaycheckOutcome.Inserted -> context.getString(
                R.string.sync_last_paycheck,
                String.format(java.util.Locale.US, "%,.2f", outcome.netAmount),
                outcome.weekNumber,
            )

            else -> context.getString(R.string.sync_paycheck_not_found)
        }
        apiClient.sendWithMenu(chatId, reply)
        return true
    }

    companion object {
        const val SAVE_ANYWAY = "pc:save"

        fun isPaycheckCallback(data: String): Boolean = data == SAVE_ANYWAY
    }
}

internal data class PendingPaycheck(
    val netAmount: Double,
    val grossAmount: Double?,
    val driverName: String?,
    val weekStartDateHint: String?,
    val messageDateSeconds: Long?,
    val rawText: String,
    val sourceFileName: String? = null,
    val sourceFilePath: String? = null,
) {
    companion object {
        fun fromPreview(preview: ReceiptPreview, amount: Double): PendingPaycheck = PendingPaycheck(
            netAmount = amount,
            grossAmount = preview.grossAmount,
            driverName = preview.driverName,
            weekStartDateHint = preview.date,
            messageDateSeconds = preview.messageDateSeconds,
            rawText = preview.extractedText,
            sourceFileName = preview.sourceFileName,
            sourceFilePath = preview.sourceFilePath,
        )
    }
}

internal class PendingPaycheckStore(private val prefs: SharedPreferences) {
    fun save(chatId: String, p: PendingPaycheck) {
        val json = JSONObject()
            .put("net", p.netAmount)
            .put("gross", p.grossAmount ?: JSONObject.NULL)
            .put("driver", p.driverName ?: JSONObject.NULL)
            .put("weekHint", p.weekStartDateHint ?: JSONObject.NULL)
            .put("msgDate", p.messageDateSeconds ?: JSONObject.NULL)
            .put("raw", p.rawText.take(MAX_RAW))
            .put("fileName", p.sourceFileName ?: JSONObject.NULL)
            .put("filePath", p.sourceFilePath ?: JSONObject.NULL)
        prefs.edit(commit = true) { putString(KEY + chatId, json.toString()) }
    }

    @Suppress("ReturnCount")
    fun load(chatId: String): PendingPaycheck? {
        val raw = prefs.getString(KEY + chatId, null) ?: return null
        val o = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        return PendingPaycheck(
            netAmount = o.optDouble("net", 0.0),
            grossAmount = if (o.isNull("gross")) null else o.optDouble("gross"),
            driverName = if (o.isNull("driver")) null else o.optString("driver"),
            weekStartDateHint = if (o.isNull("weekHint")) null else o.optString("weekHint"),
            messageDateSeconds = if (o.isNull("msgDate")) null else o.optLong("msgDate"),
            rawText = o.optString("raw"),
            sourceFileName = if (o.isNull("fileName")) null else o.optString("fileName"),
            sourceFilePath = if (o.isNull("filePath")) null else o.optString("filePath"),
        )
    }

    fun clear(chatId: String) {
        prefs.edit(commit = true) { remove(KEY + chatId) }
    }

    private companion object {
        const val KEY = "paycheck_dup_"
        const val MAX_RAW = 12_000
    }
}
