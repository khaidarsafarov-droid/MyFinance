package com.truckerload.data.local

import com.truckerload.data.local.entities.MaintenanceArchiveEntity
import com.truckerload.data.local.entities.MaintenancePhotoEntity
import com.truckerload.data.local.entities.OdometerCalibrationEntity
import com.truckerload.domain.model.OdometerCalibration
import com.truckerload.domain.model.MaintenanceVisitPhoto
import com.truckerload.data.local.entities.MaintenanceTaskEntity
import com.truckerload.domain.money.Money
import com.truckerload.domain.model.MaintenanceArchiveEntry
import com.truckerload.domain.model.MaintenanceReminderType
import com.truckerload.domain.model.MaintenanceTask

fun MaintenanceTaskEntity.toDomain(): MaintenanceTask =
    MaintenanceTask(
        id = id,
        title = title,
        startDate = startDate,
        reminderType = runCatching { MaintenanceReminderType.valueOf(reminderType) }
            .getOrDefault(MaintenanceReminderType.MILES),
        intervalMiles = intervalMiles,
        odometerAtStart = odometerAtStart,
        dueDate = dueDate,
        repeatIntervalDays = repeatIntervalDays,
        snoozeMiles = snoozeMiles,
        isCompleted = isCompleted,
        completedAt = completedAt,
        notifiedAt = notifiedAt,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

fun MaintenanceTask.toEntity(): MaintenanceTaskEntity =
    MaintenanceTaskEntity(
        id = id,
        title = title,
        startDate = startDate,
        reminderType = reminderType.name,
        intervalMiles = intervalMiles,
        odometerAtStart = odometerAtStart,
        dueDate = dueDate,
        repeatIntervalDays = repeatIntervalDays,
        snoozeMiles = snoozeMiles,
        isCompleted = isCompleted,
        completedAt = completedAt,
        notifiedAt = notifiedAt,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

fun MaintenanceArchiveEntity.toDomain(): MaintenanceArchiveEntry =
    MaintenanceArchiveEntry(
        id = id,
        serviceName = serviceName,
        serviceDate = serviceDate,
        description = description,
        amount = Money.fromCents(amount),
        photoPath = photoPath,
        ocrText = ocrText,
        createdAt = createdAt,
        odometer = odometer,
        category = category,
    )

fun MaintenanceArchiveEntry.toEntity(): MaintenanceArchiveEntity =
    MaintenanceArchiveEntity(
        id = id,
        serviceName = serviceName,
        serviceDate = serviceDate,
        description = description,
        amount = amount.cents,
        photoPath = photoPath,
        ocrText = ocrText,
        createdAt = createdAt,
        odometer = odometer,
        category = category,
    )

fun MaintenancePhotoEntity.toDomain(): MaintenanceVisitPhoto =
    MaintenanceVisitPhoto(id = id, visitCreatedAt = visitCreatedAt, path = path, addedAt = addedAt)

fun OdometerCalibrationEntity.toDomain(): OdometerCalibration = OdometerCalibration(value = value, at = at)

fun OdometerCalibration.toEntity(): OdometerCalibrationEntity = OdometerCalibrationEntity(value = value, at = at)
