package com.truckerload.presentation.screens.gallery

import java.util.Calendar
import java.util.TimeZone

/** Storage numbers and the "older than 12 months" rule behind the gallery Clean up sheet (same as iOS). */
object GalleryCleanup {
    const val OLD_MONTHS = 12
    const val BACKUP_MAX_AGE_DAYS = 7
    private const val DAY_MS = 86_400_000L

    data class Usage(val photoBytes: Long, val photoCount: Int, val scanBytes: Long, val scanCount: Int) {
        val totalBytes: Long get() = photoBytes + scanBytes
        val totalCount: Int get() = photoCount + scanCount
    }

    /** Files taken before this moment count as old. */
    fun cutoffMillis(nowMillis: Long, months: Int = OLD_MONTHS, zone: TimeZone = TimeZone.getDefault()): Long =
        Calendar.getInstance(zone).apply {
            timeInMillis = nowMillis
            add(Calendar.MONTH, -months)
        }.timeInMillis

    @Suppress("MaxLineLength")
    fun olderThan(items: List<GalleryMediaRef>, cutoff: Long): List<GalleryMediaRef> = items.filter { it.timestamp < cutoff }

    /** Clean up asks for a fresh backup first when there is none in the last [maxAgeDays] days. */
    fun needsBackup(lastBackupMillis: Long?, nowMillis: Long, maxAgeDays: Int = BACKUP_MAX_AGE_DAYS): Boolean =
        lastBackupMillis == null || nowMillis - lastBackupMillis > maxAgeDays * DAY_MS

    fun usage(photos: List<GalleryMediaRef>, scans: List<GalleryMediaRef>, bytesOf: (GalleryMediaRef) -> Long): Usage {
        val photoBytes = photos.sumOf(bytesOf)
        val scanBytes = scans.sumOf(bytesOf)
        return Usage(photoBytes, photos.size, scanBytes, scans.size)
    }
}
