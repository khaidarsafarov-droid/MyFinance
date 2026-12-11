package com.truckerload.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "maintenance_tasks",
    indices = [
        Index(value = ["isCompleted"]),
        Index(value = ["startDate"]),
        Index(value = ["dueDate"]),
    ],
)
data class MaintenanceTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val startDate: String,
    val reminderType: String,
    val intervalMiles: Double?,
    val odometerAtStart: Double?,
    val dueDate: String?,
    val repeatIntervalDays: Int? = null,
    /** Extra miles snoozed onto the mileage target in this cycle. */
    @ColumnInfo(defaultValue = "0") val snoozeMiles: Long = 0L,
    val isCompleted: Boolean,
    val completedAt: Long?,
    val notifiedAt: Long?,
    val createdAt: Long,
    val updatedAt: Long,
)

/**
 * One photo attached to a service visit (receipt or anything else). Stored only, never read by OCR.
 * A visit is the group of [MaintenanceArchiveEntity] rows that share a createdAt, so the photo is
 * keyed by that value and survives edits of the visit's items.
 */
@Entity(
    tableName = "maintenance_photos",
    indices = [Index(value = ["visitCreatedAt"])],
)
data class MaintenancePhotoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val visitCreatedAt: Long,
    val path: String,
    val addedAt: Long,
)

@Entity(
    tableName = "maintenance_archive",
    indices = [
        Index(value = ["serviceDate"]),
        Index(value = ["createdAt"]),
    ],
)
data class MaintenanceArchiveEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val serviceName: String = "",
    val serviceDate: String,
    val description: String,
    /** Service cost in cents. */
    val amount: Long,
    val photoPath: String?,
    val ocrText: String?,
    val createdAt: Long,
    /** Truck odometer (miles) at the visit. */
    val odometer: Long? = null,
    /** oil, tires, inspection, repair or other. */
    @ColumnInfo(defaultValue = "other") val category: String = "other",
)

/** The last real odometer the driver typed ("Update odometer"). A single row, [id] = 1. */
@Entity(tableName = "odometer_calibration")
data class OdometerCalibrationEntity(@PrimaryKey val id: Int = SINGLE_ID, val value: Long, val at: Long) {
    companion object {
        const val SINGLE_ID = 1
    }
}
