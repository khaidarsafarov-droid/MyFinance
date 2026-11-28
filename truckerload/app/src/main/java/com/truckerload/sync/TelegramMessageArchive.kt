package com.truckerload.sync

import android.content.Context
import com.truckerload.data.preferences.AccountIds
import com.truckerload.domain.parser.UntrustedJson
import org.json.JSONObject
import java.io.File

/**
 * Локальный архив текстов, присланных в Telegram-бот.
 * Нужен для команды «восстанови» — Telegram API не отдаёт старую историю чата.
 *
 * File is scoped per [userId] so account B cannot read account A’s bot history.
 */
class TelegramMessageArchive(
    context: Context,
    userId: String,
) {

    private val file = File(
        context.filesDir,
        // FIX: per-account archive path — shared file leaked history across users
        "telegram_message_archive_${AccountIds.sanitizeFilePart(userId)}.jsonl",
    )

    fun append(text: String, messageDateSeconds: Long?, updateId: Long? = null) {
        val trimmed = text.trim()
        if (trimmed.isBlank()) return
        val hash = trimmed.hashCode()
        synchronized(lock) {
            val index = indexFor(file)
            if (updateId != null && updateId in index.updateIds) return
            if (hash in index.hashes) return
            val entry = JSONObject()
                .put("text", trimmed)
                .put("hash", hash)
                .put("dateSeconds", messageDateSeconds ?: 0L)
                .put("archivedAt", System.currentTimeMillis())
            updateId?.let { entry.put("updateId", it) }
            file.appendText(entry.toString() + "\n")
            updateId?.let { index.updateIds.add(it) }
            index.hashes.add(hash)
            index.stamp = FileStamp.of(file)
        }
    }

    fun getAll(): List<ArchivedTelegramMessage> = synchronized(lock) {
        if (!file.exists()) return emptyList()
        file.useLines { lines ->
            lines.mapNotNull { line ->
                runCatching {
                    if (line.length > UntrustedJson.MAX_CHARS) return@runCatching null
                    val obj = JSONObject(line)
                    ArchivedTelegramMessage(
                        text = obj.getString("text"),
                        messageDateSeconds = obj.optLong("dateSeconds").takeIf { it > 0L }
                    )
                }.getOrNull()
            }.toList()
        }.sortedWith(compareBy({ it.messageDateSeconds ?: Long.MAX_VALUE }, { it.text }))
    }

    fun count(): Int = synchronized(lock) {
        if (!file.exists()) return 0
        file.useLines { lines -> lines.count { it.isNotBlank() } }
    }

    data class ArchivedTelegramMessage(
        val text: String,
        val messageDateSeconds: Long?
    )

    /** Size and mtime of the file when the index last matched it. */
    private data class FileStamp(val length: Long, val modified: Long) {
        companion object {
            fun of(file: File): FileStamp {
                if (!file.exists()) return FileStamp(-1L, 0L)
                return FileStamp(file.length(), file.lastModified())
            }
        }
    }

    /** Dedup keys already in one archive file, so [append] does not re-read the file. */
    private class ArchiveIndex(var stamp: FileStamp) {
        val updateIds = HashSet<Long>()
        val hashes = HashSet<Int>()
    }

    companion object {
        private val lock = Any()

        /** Per-file index, keyed by absolute path. Guarded by [lock]. */
        private val indexes = HashMap<String, ArchiveIndex>()

        /**
         * Index for [file], loaded once by streaming its lines. Rebuilt when the file
         * changed outside [append] (account copy, restore, deletion), detected by size and mtime.
         */
        private fun indexFor(file: File): ArchiveIndex {
            val stamp = FileStamp.of(file)
            indexes[file.absolutePath]?.takeIf { it.stamp == stamp }?.let { return it }
            val index = ArchiveIndex(stamp)
            if (file.exists()) {
                file.useLines { lines ->
                    lines.forEach { line ->
                        if (line.isBlank() || line.length > UntrustedJson.MAX_CHARS) return@forEach
                        runCatching {
                            val obj = JSONObject(line)
                            if (obj.has("updateId")) index.updateIds.add(obj.optLong("updateId"))
                            index.hashes.add(obj.optInt("hash"))
                        }
                    }
                }
            }
            indexes[file.absolutePath] = index
            return index
        }

        internal fun clearIndexForTests() = synchronized(lock) { indexes.clear() }
    }
}
