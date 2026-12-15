package com.truckerload.sync.telegram

import android.content.SharedPreferences
import androidx.core.content.edit
import com.truckerload.data.repository.DieselRepository
import com.truckerload.data.repository.LoadRepository
import com.truckerload.data.repository.PaycheckRepository
import com.truckerload.sync.TelegramChatRestore

/**
 * Texts that arrived before `/start` are stored, the Telegram offset still advances,
 * and pairing imports only those saved update ids.
 */
internal object TelegramPairingReplay {
    private const val KEY = "unpaired_pending_update_ids"

    fun remember(prefs: SharedPreferences, updateId: Long) {
        val next = prefs.getStringSet(KEY, emptySet()).orEmpty().toMutableSet()
        next += updateId.toString()
        prefs.edit { putStringSet(KEY, next) }
    }

    suspend fun importPending(
        chatId: String,
        chatRestore: TelegramChatRestore,
        messageParser: TelegramMessageParser,
        loadRepository: LoadRepository,
        paycheckRepository: PaycheckRepository,
        dieselRepository: DieselRepository,
        prefs: SharedPreferences,
    ): Int {
        val ids = prefs.getStringSet(KEY, emptySet()).orEmpty().toSet()
        if (ids.isEmpty()) return 0
        val wanted = ids.mapNotNull { it.toLongOrNull() }.toSet()
        val rows = chatRestore.pendingRows(chatId, wanted)
        val rowIds = rows.mapNotNull { it.updateId }.toSet()
        // Ids with no saved message cannot be imported. Keep every row until it succeeds.
        val pending = ids.filter { it.toLongOrNull() in rowIds }.toMutableSet()
        publishPending(prefs, pending)
        drainReplay(pending, rows.map { it.updateId }, publish = { publishPending(prefs, it) }) { index ->
            val row = rows[index]
            messageParser.processMessage(
                text = row.text,
                messageDateSeconds = row.messageDateSeconds,
                loadRepository = loadRepository,
                paycheckRepository = paycheckRepository,
                dieselRepository = dieselRepository,
                prefs = prefs,
                chatId = chatId,
            )
        }
        return rows.size
    }

    /**
     * [process] runs before that id is removed. A throw or a killed process leaves the
     * rest of the stash for the next `/start`.
     */
    internal suspend fun drainReplay(
        pending: MutableSet<String>,
        updateIds: List<Long?>,
        publish: (Set<String>) -> Unit,
        process: suspend (Int) -> Unit,
    ) {
        updateIds.forEachIndexed { index, updateId ->
            process(index)
            if (updateId != null) pending.remove(updateId.toString())
            publish(pending.toSet())
        }
    }

    private fun publishPending(prefs: SharedPreferences, pending: Set<String>) {
        prefs.edit {
            if (pending.isEmpty()) remove(KEY) else putStringSet(KEY, HashSet(pending))
        }
    }
}
