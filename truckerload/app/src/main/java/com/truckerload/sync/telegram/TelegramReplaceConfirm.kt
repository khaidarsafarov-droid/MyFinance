package com.truckerload.sync.telegram

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.truckerload.R
import com.truckerload.data.repository.LoadRepository
import com.truckerload.domain.model.Load
import com.truckerload.domain.model.Stop
import com.truckerload.domain.model.StopType
import com.truckerload.domain.money.Money
import com.truckerload.domain.parser.LoadChangeDetector
import com.truckerload.domain.parser.compareLoads
import com.truckerload.sync.TelegramLoadHandler
import org.json.JSONArray
import org.json.JSONObject

/**
 * A document (or text) with the same Trip ID as a saved load but different fields is not
 * replaced silently. The bot asks with Replace / Keep old buttons and holds the parsed load
 * in prefs until the driver answers (or a newer document replaces the question).
 */
internal class TelegramReplaceConfirm(
    private val context: Context,
    private val apiClient: TelegramApiClient,
) {
    /**
     * Splits [loads] into the ones that can be saved now and the ones that need a decision.
     * Returns the reply for the saved part (may be empty) and whether a question was asked.
     */
    suspend fun split(
        chatId: String,
        loads: List<Load>,
        loadRepository: LoadRepository,
        prefs: SharedPreferences,
    ): Split {
        val ready = mutableListOf<Load>()
        val conflicts = mutableListOf<Pair<Load, Load>>()
        for (load in loads) {
            val existing = load.tripId.takeIf { it.isNotBlank() }?.let { loadRepository.getByTripId(it) }
            if (existing != null && needsConfirmation(existing, load)) {
                conflicts += existing to load
            } else {
                ready += load
            }
        }
        if (conflicts.isNotEmpty()) {
            PendingReplaceStore(prefs).save(chatId, conflicts.map { it.second })
            for ((existing, incoming) in conflicts) {
                apiClient.sendHtml(
                    chatId = chatId,
                    html = questionText(existing, incoming),
                    replyMarkup = keyboard(),
                )
            }
        }
        return Split(ready = ready, asked = conflicts.isNotEmpty())
    }

    data class Split(val ready: List<Load>, val asked: Boolean)

    /** Handles rp:replace / rp:keep. Returns false when [data] is not a replace-confirm button. */
    suspend fun handleCallback(
        data: String,
        chatId: String,
        loadRepository: LoadRepository,
        prefs: SharedPreferences,
    ): Boolean {
        if (data != REPLACE && data != KEEP) return false
        val store = PendingReplaceStore(prefs)
        val pending = store.load(chatId)
        store.clear(chatId)
        if (pending.isEmpty()) {
            apiClient.sendWithMenu(chatId, context.getString(R.string.sync_replace_expired))
            return true
        }
        if (data == KEEP) {
            apiClient.sendWithMenu(chatId, context.getString(R.string.sync_replace_kept, pending.first().tripId))
            return true
        }
        val reply = TelegramLoadHandler(context, loadRepository).handleLoads(
            loads = pending,
            rawMessage = pending.first().rawMessage,
            messageDateSeconds = null,
        )
        apiClient.sendWithMenu(chatId, reply)
        return true
    }

    private fun questionText(existing: Load, incoming: Load): String {
        val changes = LoadChangeDetector.detectChanges(existing, incoming)
        val list = if (changes.isEmpty()) "" else "\n" + changes.joinToString("\n") { "• " + it }
        return context.getString(R.string.sync_replace_confirm, incoming.tripId) + list
    }

    private fun keyboard(): JSONObject = JSONObject().put(
        "inline_keyboard",
        JSONArray().put(
            JSONArray()
                .put(JSONObject().put("text", context.getString(R.string.sync_replace_btn_replace)).put("callback_data", REPLACE))
                .put(JSONObject().put("text", context.getString(R.string.sync_replace_btn_keep)).put("callback_data", KEEP)),
        ),
    )

    companion object {
        const val REPLACE = "rp:replace"
        const val KEEP = "rp:keep"

        fun isReplaceCallback(data: String): Boolean = data == REPLACE || data == KEEP

        /** Same Trip ID and at least one compared field differs. */
        fun needsConfirmation(existing: Load, incoming: Load): Boolean {
            if (!existing.tripId.trim().equals(incoming.tripId.trim(), ignoreCase = true)) return false
            val comparison = compareLoads(old = existing, new = incoming)
            return !comparison.isIdentical()
        }
    }
}

/** Parsed loads waiting for Replace / Keep old, one list per chat. */
internal class PendingReplaceStore(private val prefs: SharedPreferences) {
    fun save(chatId: String, loads: List<Load>) {
        val array = JSONArray()
        loads.forEach { array.put(encode(it)) }
        prefs.edit(commit = true) {
            putString(KEY + chatId, array.toString())
            putLong(TIME + chatId, System.currentTimeMillis())
        }
    }

    fun load(chatId: String): List<Load> {
        val at = prefs.getLong(TIME + chatId, 0L)
        if (at != 0L && System.currentTimeMillis() - at > TTL_MS) return emptyList()
        val raw = prefs.getString(KEY + chatId, null) ?: return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return (0 until array.length()).mapNotNull { i -> array.optJSONObject(i)?.let(::decode) }
    }

    fun clear(chatId: String) {
        prefs.edit(commit = true) {
            remove(KEY + chatId)
            remove(TIME + chatId)
        }
    }

    companion object {
        private const val KEY = "replace_pending_"
        private const val TIME = "replace_pending_at_"
        private const val TTL_MS = 24L * 60L * 60L * 1000L

        fun encode(load: Load): JSONObject = JSONObject().apply {
            put("id", load.id)
            put("tripId", load.tripId)
            put("date", load.date)
            put("rateCents", load.totalRate.cents)
            put("miles", load.totalMiles)
            put("pointA", load.pointA)
            put("pointB", load.pointB)
            put("puCount", load.puCount)
            put("delCount", load.delCount)
            put("weekNumber", load.weekNumber)
            put("year", load.year)
            put("rawMessage", load.rawMessage)
            put("parsedAt", load.parsedAt)
            put("updatedAt", load.updatedAt)
            put("route", load.route)
            put("stopCount", load.stopCount)
            load.pickupDate?.let { put("pickupDate", it) }
            put(
                "stops",
                JSONArray().apply {
                    load.stops.forEach { s ->
                        put(
                            JSONObject()
                                .put("id", s.id)
                                .put("loadId", s.loadId)
                                .put("stopNumber", s.stopNumber)
                                .put("type", s.type.name)
                                .put("puNumber", s.puNumber ?: JSONObject.NULL)
                                .put("note", s.note ?: JSONObject.NULL)
                                .put("scheduledTime", s.scheduledTime)
                                .put("timezone", s.timezone)
                                .put("facilityCode", s.facilityCode ?: JSONObject.NULL)
                                .put("fullAddress", s.fullAddress)
                                .put("city", s.city)
                                .put("state", s.state)
                                .put("zip", s.zip),
                        )
                    }
                },
            )
        }

        fun decode(o: JSONObject): Load? = runCatching {
            val stopsJson = o.optJSONArray("stops") ?: JSONArray()
            val stops = (0 until stopsJson.length()).map { i ->
                val s = stopsJson.getJSONObject(i)
                Stop(
                    id = s.optInt("id"),
                    loadId = s.optString("loadId"),
                    stopNumber = s.optInt("stopNumber"),
                    type = runCatching { StopType.valueOf(s.optString("type")) }.getOrDefault(StopType.PU),
                    puNumber = s.optStringOrNull("puNumber"),
                    note = s.optStringOrNull("note"),
                    scheduledTime = s.optString("scheduledTime"),
                    timezone = s.optString("timezone"),
                    facilityCode = s.optStringOrNull("facilityCode"),
                    fullAddress = s.optString("fullAddress"),
                    city = s.optString("city"),
                    state = s.optString("state"),
                    zip = s.optString("zip"),
                )
            }
            Load(
                id = o.optString("id"),
                tripId = o.optString("tripId"),
                date = o.optString("date"),
                totalRate = Money.fromCents(o.optLong("rateCents")),
                totalMiles = o.optDouble("miles", 0.0),
                pointA = o.optString("pointA"),
                pointB = o.optString("pointB"),
                puCount = o.optInt("puCount"),
                delCount = o.optInt("delCount"),
                weekNumber = o.optInt("weekNumber"),
                year = o.optInt("year"),
                rawMessage = o.optString("rawMessage"),
                parsedAt = o.optLong("parsedAt"),
                updatedAt = o.optLong("updatedAt"),
                route = o.optString("route"),
                stopCount = o.optInt("stopCount"),
                pickupDate = o.optStringOrNull("pickupDate"),
                stops = stops,
            )
        }.getOrNull()

        private fun JSONObject.optStringOrNull(key: String): String? =
            if (isNull(key) || !has(key)) null else optString(key)
    }
}
