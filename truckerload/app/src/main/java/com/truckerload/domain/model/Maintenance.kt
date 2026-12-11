package com.truckerload.domain.model

import com.truckerload.domain.money.Money

enum class MaintenanceReminderType {
    MILES,
    DATE,
}

data class MaintenanceTask(
    val id: Long = 0,
    val title: String,
    val startDate: String,
    val reminderType: MaintenanceReminderType,
    val intervalMiles: Double? = null,
    val odometerAtStart: Double? = null,
    val dueDate: String? = null,
    /** Days between occurrences. Null or 0 is a one-shot date reminder. */
    val repeatIntervalDays: Int? = null,
    val isCompleted: Boolean = false,
    val completedAt: Long? = null,
    val notifiedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

data class MaintenanceArchiveEntry(
    val id: Long = 0,
    val serviceName: String = "",
    val serviceDate: String,
    val description: String,
    val amount: Money,
    val photoPath: String? = null,
    val ocrText: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
) {
    fun toReceiptData(): ReceiptData = ReceiptData.fromArchive(this)
}

/**
 * A photo attached to a service visit, kept as a plain file (no recognition).
 * [id] is null for the single photo that older builds stored on the visit's rows.
 */
data class MaintenanceVisitPhoto(
    val id: Long?,
    val visitCreatedAt: Long,
    val path: String,
    val addedAt: Long = 0L,
)

/** Progress snapshot for a miles-based or date-based ТО task. */
data class MaintenanceProgress(
    val task: MaintenanceTask,
    val milesDrivenSinceStart: Double,
    val estimatedOdometer: Double?,
    val targetOdometer: Double?,
    val milesRemaining: Double?,
    val daysRemaining: Long?,
    val isDue: Boolean,
    val loadsCounted: Int = 0,
    val progressFraction: Float = 0f,
)
