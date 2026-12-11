package com.truckerload.data.backup

import androidx.annotation.Keep
import com.truckerload.data.local.entities.MaintenancePhotoEntity
import com.truckerload.domain.maintenance.MaintenanceCategory
import com.truckerload.domain.model.MaintenanceArchiveEntry
import com.truckerload.domain.model.MaintenanceReminderType
import com.truckerload.domain.model.MaintenanceTask
import com.truckerload.domain.model.OdometerCalibration
import com.truckerload.domain.money.Money

@Keep
data class BackupMaintenanceTask(
    val id: Long = 0,
    val title: String = "",
    val startDate: String = "",
    val reminderType: String = MaintenanceReminderType.DATE.name,
    val intervalMiles: Double? = null,
    val odometerAtStart: Double? = null,
    val dueDate: String? = null,
    /** Legacy Android name of [intervalDays]; still written so older builds keep the repeat. */
    val repeatIntervalDays: Int? = null,
    /** Repeat in days (shared name with iOS). Read first; [repeatIntervalDays] is the fallback. */
    val intervalDays: Int? = null,
    /** Miles snoozed onto the mileage target in the current cycle. */
    val snoozeMiles: Long? = null,
    val isCompleted: Boolean = false,
    val completedAt: Long? = null,
    val notifiedAt: Long? = null,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
) {
    fun toDomain(): MaintenanceTask = MaintenanceTask(
        id = id,
        title = title,
        startDate = startDate,
        reminderType = runCatching { MaintenanceReminderType.valueOf(reminderType) }
            .getOrDefault(MaintenanceReminderType.DATE),
        intervalMiles = intervalMiles,
        odometerAtStart = odometerAtStart,
        dueDate = dueDate,
        repeatIntervalDays = (intervalDays ?: repeatIntervalDays)?.takeIf { it > 0 },
        snoozeMiles = snoozeMiles?.coerceAtLeast(0L) ?: 0L,
        isCompleted = isCompleted,
        completedAt = completedAt,
        notifiedAt = notifiedAt,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )
}

@Keep
data class BackupMaintenanceArchive(
    val id: Long = 0,
    val serviceName: String = "",
    val serviceDate: String = "",
    val description: String = "",
    val amount: Double = 0.0,
    val photoPath: String? = null,
    val ocrText: String? = null,
    val createdAt: Long = 0,
    /** Truck odometer (miles) at the visit. Null = not recorded or an older file. */
    val odometer: Long? = null,
    /** oil, tires, inspection, repair, other. Null = older file ("other"). */
    val category: String? = null,
) {
    fun toDomain(): MaintenanceArchiveEntry = MaintenanceArchiveEntry(
        id = id,
        serviceName = serviceName,
        serviceDate = serviceDate,
        description = description,
        amount = Money.fromDollars(amount),
        photoPath = photoPath,
        ocrText = ocrText,
        createdAt = createdAt,
        odometer = odometer?.takeIf { it > 0L },
        category = MaintenanceCategory.fromKey(category).key,
    )
}

/** Last "Update odometer" reading: miles and epoch millis. Backup key `odometerCalibration`. */
@Keep
data class BackupOdometerCalibration(val value: Long = 0, val at: Long = 0) {
    fun toDomain(): OdometerCalibration? = if (value > 0L && at > 0L) OdometerCalibration(value, at) else null

    companion object {
        fun from(calibration: OdometerCalibration) = BackupOdometerCalibration(calibration.value, calibration.at)
    }
}

/** A photo attached to a service visit. The file travels in the zip as `media/maintphotos/mp<id>`. */
@Keep
data class BackupMaintenancePhoto(
    val id: Long = 0,
    val visitCreatedAt: Long = 0,
    val path: String = "",
    val addedAt: Long = 0,
) {
    fun toEntity(): MaintenancePhotoEntity =
        MaintenancePhotoEntity(id = id, visitCreatedAt = visitCreatedAt, path = path, addedAt = addedAt)

    companion object {
        fun from(entity: MaintenancePhotoEntity) = BackupMaintenancePhoto(
            id = entity.id,
            visitCreatedAt = entity.visitCreatedAt,
            path = entity.path,
            addedAt = entity.addedAt,
        )
    }
}
