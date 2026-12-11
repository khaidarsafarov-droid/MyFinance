package com.truckerload.domain.finance

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Business-date helpers. A stored `yyyy-MM-dd` is data, never converted through an instant. */
object FinanceDates {
    private const val ISO_LEN = 10

    @Suppress("ReturnCount")
    fun parseIso(raw: String?): LocalDate? {
        val text = raw?.trim() ?: return null
        if (text.length != ISO_LEN) return null
        return runCatching { LocalDate.parse(text) }.getOrNull()
    }

    /** Calendar date of [epochMs] in [zone] (migration / legacy backfill only). */
    fun localDateOf(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDate().toString()

    /**
     * Backup reader order: valid `yyyy-MM-dd` (trimmed) -> `yyyy-MM-dd[T ]...` literal prefix ->
     * epoch ms in [zone] -> local date of [createdAtMs] -> null.
     */
    @Suppress("ReturnCount")
    fun parseBackupDate(raw: String?, rawEpochMs: Long?, createdAtMs: Long?, zone: ZoneId): String? {
        val text = raw?.trim().orEmpty()
        parseIso(text)?.let { return it.toString() }
        if (text.length > ISO_LEN && (text[ISO_LEN] == 'T' || text[ISO_LEN] == ' ')) {
            parseIso(text.substring(0, ISO_LEN))?.let { return it.toString() }
        }
        val numeric = rawEpochMs ?: text.toLongOrNull()
        if (numeric != null) return localDateOf(numeric, zone)
        return createdAtMs?.let { localDateOf(it, zone) }
    }

    /** Bare receipt file name: strips any `/`, `\` or `file://` prefix; blank -> null. */
    fun receiptName(path: String?): String? {
        val text = path?.trim().orEmpty()
        if (text.isEmpty()) return null
        val last = text.replace('\\', '/').substringAfterLast('/').trim()
        return last.ifEmpty { null }
    }

    /** `receiptFileName` wins over `receiptPhotoPath` when both are non-blank. */
    fun receiptName(fileName: String?, photoPath: String?): String? = receiptName(fileName) ?: receiptName(photoPath)
}
