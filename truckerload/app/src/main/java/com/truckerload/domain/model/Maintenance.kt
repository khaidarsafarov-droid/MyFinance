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
    /** Extra miles added to the mileage target by snooze in this cycle; reset by "Done". */
    val snoozeMiles: Long = 0L,
    val isCompleted: Boolean = false,
    val completedAt: Long? = null,
    val notifiedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    /** Repeat in days (backup name `intervalDays`; stored as `repeatIntervalDays`). */
    val intervalDays: Int? get() = repeatIntervalDays?.takeIf { it > 0 }

    /** True when the reminder has a mileage target (interval > 0). */
    val hasMileTarget: Boolean get() = (intervalMiles ?: 0.0) > 0.0
}

data class MaintenanceArchiveEntry(
    val id: Long = 0,
    val serviceName: String = "",
    val serviceDate: String,
    val description: String,
    val amount: Money,
    val photoPath: String? = null,
    val ocrText: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    /** Truck odometer (miles) at the visit; the same value on every row of a visit. */
    val odometer: Long? = null,
    /** [com.truckerload.domain.maintenance.MaintenanceCategory] key: oil, tires, inspection, repair, other. */
    val category: String = "other",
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

/** A real odometer reading the driver typed ("Update odometer"). Miles; [at] is epoch millis. */
data class OdometerCalibration(val value: Long, val at: Long)

/** Card state: normal, due soon (≤ 1,000 mi or ≤ 14 days left), or overdue / due now. */
enum class MaintenanceDueState {
    OK,
    DUE_SOON,
    OVERDUE,
}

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
    /** Miles past the mileage target (0 when not past); null without a mileage target. */
    val milesOverdue: Double? = null,
    /** Target date (YYYY-MM-DD) when the reminder has one. */
    val targetDate: String? = null,
    val dueState: MaintenanceDueState = if (isDue) MaintenanceDueState.OVERDUE else MaintenanceDueState.OK,
)
