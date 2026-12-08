package com.truckerload.sync

import android.content.Context
import com.truckerload.R
import com.truckerload.data.preferences.SettingsDataStore
import com.truckerload.data.local.DeletedLoadLookupImpl
import com.truckerload.data.repository.LoadRepository
import com.truckerload.data.repository.RoomLoadStore
import com.truckerload.domain.model.Load
import com.truckerload.domain.parser.LoadParsingEngine
import com.truckerload.domain.units.DisplayUnits
import com.truckerload.domain.parser.LoadProcessor
import com.truckerload.domain.parser.ParseInput
import com.truckerload.domain.parser.ParserConfig
import com.truckerload.domain.parser.ProcessingResult
import com.truckerload.utils.FeedbackManager
import com.truckerload.widget.WidgetRefresh

class TelegramLoadHandler(
    private val context: Context,
    private val loadRepository: LoadRepository,
    private val loadProcessor: LoadProcessor = LoadProcessor(
        RoomLoadStore(loadRepository),
        DeletedLoadLookupImpl(context),
    ),
    private val settingsDataStore: SettingsDataStore,
) {
    suspend fun handleMessage(
        message: String,
        messageDateSeconds: Long? = null,
        playFeedback: Boolean = true,
    ): String {
        val referenceMillis = messageDateSeconds?.times(1000) ?: System.currentTimeMillis()
        val parsedLoads = LoadParsingEngine.parse(
            ParseInput.TelegramMessage(
                text = message,
                messageDateSeconds = messageDateSeconds,
                referenceMillis = referenceMillis,
            ),
        ).getOrNull().orEmpty()
        if (parsedLoads.isEmpty()) {
            return context.getString(R.string.sync_no_new_data)
        }
        return handleLoads(parsedLoads, message, messageDateSeconds, playFeedback)
    }

    suspend fun handleLoads(
        loads: List<Load>,
        rawMessage: String,
        messageDateSeconds: Long? = null,
        playFeedback: Boolean = true,
    ): String {
        val results = processLoadsStructured(loads, rawMessage, messageDateSeconds, playFeedback)
        return loads.mapIndexed { index, load ->
            formatResult(results[index], load)
        }.joinToString("\n\n")
    }

    suspend fun processLoadsStructured(
        loads: List<Load>,
        rawMessage: String,
        messageDateSeconds: Long? = null,
        playFeedback: Boolean = true,
    ): List<ProcessingResult> {
        if (loads.isEmpty()) return emptyList()
        val config = parserConfig()
        val results = loadProcessor.processLoads(
            parsedLoads = loads.map { it.copy(rawMessage = rawMessage) },
            config = config,
            messageDateSeconds = messageDateSeconds,
            playFeedback = false,
            reviveDeleted = true,
        )
        notifyIfChanged(results, playFeedback)
        rememberLast(results, loads)
        return results
    }

    private fun rememberLast(results: List<ProcessingResult>, loads: List<Load>) {
        val saved = results.zip(loads).lastOrNull { (result, _) ->
            result !is ProcessingResult.Skipped
        }?.second ?: return
        TelegramLastLoad.remember(context, saved)
    }

    private suspend fun parserConfig(): ParserConfig =
        ParserConfig(
            autoUpdate = settingsDataStore.getParserAutoUpdateOnce(),
            priceThresholdPercent = settingsDataStore.getParserPriceThresholdOnce(),
        )

    private suspend fun notifyIfChanged(results: List<ProcessingResult>, playFeedback: Boolean) {
        val changed = results.any {
            it is ProcessingResult.Added ||
                it is ProcessingResult.Updated ||
                it is ProcessingResult.Replaced
        }
        if (!changed) return
        // Await Room→Glance so the home-screen widget paints before the bot replies.
        WidgetRefresh.refreshAndUpdate(context)
        if (playFeedback) {
            FeedbackManager.onLoadAdded()
        }
    }

    fun formatProcessingResult(result: ProcessingResult, load: Load): String =
        formatResult(result, load)

    private fun formatResult(result: ProcessingResult, load: Load): String =
        formatResult(result, load.tripId, TelegramLoadReply.detail(load))

    private fun formatResult(result: ProcessingResult, tripId: String, detail: String): String {
        val head = when (result) {
            ProcessingResult.Added ->
                context.getString(R.string.load_added, tripId)
            is ProcessingResult.Updated ->
                context.getString(R.string.load_updated, tripId) + "\n" +
                    context.getString(R.string.changes_detected) + ": " +
                    result.changes.joinToString(", ") { localizeChange(it) }
            is ProcessingResult.Replaced ->
                context.getString(R.string.load_replaced, tripId) + "\n" + replacedReason(result.reason)
            is ProcessingResult.Skipped ->
                context.getString(R.string.load_skipped, tripId) + "\n" + skippedReason(result.reason)
        }
        return if (detail.isBlank()) head else "$head\n$detail"
    }

    private fun skippedReason(reason: String): String = when (reason) {
        "Deleted" -> context.getString(R.string.p0_load_skip_deleted)
        "No changes" -> context.getString(R.string.p0_load_skip_no_changes)
        "Auto-update disabled" -> context.getString(R.string.p0_load_skip_auto_off)
        else -> reason
    }

    private fun replacedReason(reason: String): String {
        val trip = TRIP_REPLACED.matchEntire(reason) ?: return context.getString(R.string.p0_load_replaced_reason)
        return context.getString(R.string.p0_reason_trip_replaced, trip.groupValues[1], trip.groupValues[2])
    }

    private fun localizeChange(raw: String): String {
        val parts = raw.split(": ", limit = 2)
        val miles = if (DisplayUnits.isMetric) R.string.p0_change_km else R.string.p0_change_miles
        val label = when (parts[0]) {
            "totalRate" -> context.getString(R.string.p0_change_rate)
            "totalMiles" -> context.getString(miles)
            "stopCount" -> context.getString(R.string.p0_change_stops)
            "stopAddress" -> context.getString(R.string.p0_change_address)
            "stopStatus" -> context.getString(R.string.p0_change_status)
            else -> parts[0]
        }
        return if (parts.size == 2) "$label: ${parts[1]}" else label
    }

    private companion object {
        val TRIP_REPLACED = Regex("""tripId: (.+) → (.+)""")
    }
}
