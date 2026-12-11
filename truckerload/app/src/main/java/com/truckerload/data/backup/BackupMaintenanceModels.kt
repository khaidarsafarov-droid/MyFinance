package com.truckerload.data.backup

import androidx.annotation.Keep
import com.truckerload.data.local.entities.MaintenancePhotoEntity
import com.truckerload.domain.model.MaintenanceArchiveEntry
import com.truckerload.domain.money.Money
import com.truckerload.domain.model.MaintenanceReminderType
import com.truckerload.domain.model.MaintenanceTask

@Keep
data class BackupMaintenanceTask(
    val id: Long = 0,
    val title: String = "",
    val startDate: String = "",
    val reminderType: String = MaintenanceReminderType.DATE.name,
    val intervalMiles: Double? = null,
    val odometerAtStart: Double? = null,
    val dueDate: String? = null,
    val repeatIntervalDays: Int? = null,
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
        repeatIntervalDays = repeatIntervalDays,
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
    )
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
