package com.truckerload.data.local.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "scans",
    indices = [
        Index(value = ["timestamp"]),
        Index(value = ["loadId"]),
        Index(value = ["cloudSyncStatus"]),
        Index(value = ["linkedEntityType", "linkedEntityId"]),
    ],
)
data class ScanEntity(
    @PrimaryKey val id: String,
    val fileName: String,
    val filePath: String,
    val timestamp: Long,
    val fileSizeBytes: Long,
    val pageCount: Int,
    val ocrText: String = "",
    val loadId: String? = null,
    val category: String = "OTHER",
    val cloudMediaId: String? = null,
    val cloudSyncStatus: String = CLOUD_LOCAL,
    val cloudUpdatedAt: Long = 0,
    /** What this scan is attached to: load, diesel, paycheck, maintenance or expense. Null = unlinked. */
    val linkedEntityType: String? = null,
    val linkedEntityId: String? = null,
    /** Document type: BOL, RATE_CON, LUMPER, SCALE, RECEIPT or OTHER (2#7). Null = not tagged. */
    val docTag: String? = null,
) {
    companion object {
        const val CLOUD_LOCAL = "LOCAL"
        const val CLOUD_PENDING = "PENDING"
        const val CLOUD_SYNCED = "SYNCED"
        const val CLOUD_FAILED = "FAILED"
    }
}
