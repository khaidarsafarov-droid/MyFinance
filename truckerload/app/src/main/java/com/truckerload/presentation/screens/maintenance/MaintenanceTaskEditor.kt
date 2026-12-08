package com.truckerload.presentation.screens.maintenance

import com.truckerload.domain.maintenance.MaintenanceReminderPlanner
import com.truckerload.domain.model.MaintenanceArchiveEntry
import com.truckerload.domain.model.MaintenanceReminderType
import com.truckerload.domain.model.MaintenanceTask
import com.truckerload.domain.parser.DecimalInput
import com.truckerload.domain.units.MeasurementUnits
import java.util.Locale

internal sealed interface TaskBuild {
    data class Ready(val task: MaintenanceTask) : TaskBuild
    data class Invalid(val errorKey: String) : TaskBuild
}

/** Turns the reminder form into a task, and a saved task back into the form. */
internal object MaintenanceTaskEditor {

    private const val MAX_REPEAT_DAYS = 3_650

    fun draftFrom(task: MaintenanceTask, metric: Boolean): TaskDraft = TaskDraft(
        title = task.title,
        startDate = task.startDate,
        reminderType = task.reminderType,
        intervalMiles = task.intervalMiles?.let { formatStoredMiles(it, metric) }.orEmpty(),
        odometerAtStart = task.odometerAtStart?.let { formatStoredMiles(it, metric) }.orEmpty(),
        dueDate = task.dueDate?.takeIf { it.isNotBlank() } ?: TaskDraft().dueDate,
        repeatEveryDays = task.repeatIntervalDays?.takeIf { it > 0 }?.toString().orEmpty(),
        editingTaskId = task.id,
    )

    fun resolve(draft: TaskDraft): TaskBuild {
        val title = draft.title.trim()
        if (title.isBlank()) return TaskBuild.Invalid("empty_title")
        return when (draft.reminderType) {
            MaintenanceReminderType.MILES -> milesTask(draft, title)
            MaintenanceReminderType.DATE -> dateTask(draft, title)
            MaintenanceReminderType.MILES_OR_DATE -> eitherTask(draft, title)
        }
    }

    /**
     * Keeps id, created time, and completed state when [existing] is an edit.
     * A changed fingerprint clears [MaintenanceTask.notifiedAt] so the new
     * interval can ring again.
     */
    fun withIdentity(ready: MaintenanceTask, existing: MaintenanceTask?, nowMillis: Long): MaintenanceTask {
        if (existing == null) {
            return ready.copy(createdAt = nowMillis, updatedAt = nowMillis)
        }
        val merged = ready.copy(
            id = existing.id,
            isCompleted = existing.isCompleted,
            completedAt = existing.completedAt,
            notifiedAt = existing.notifiedAt,
            createdAt = existing.createdAt,
            updatedAt = nowMillis,
        )
        val definitionChanged = MaintenanceReminderPlanner.fingerprint(existing) !=
            MaintenanceReminderPlanner.fingerprint(merged)
        return if (definitionChanged) merged.copy(notifiedAt = null) else merged
    }

    private fun milesTask(draft: TaskDraft, title: String): TaskBuild {
        val interval = DecimalInput.parse(draft.intervalMiles)?.let(MeasurementUnits::storedDistance)
        val odometer = DecimalInput.parse(draft.odometerAtStart)?.let(MeasurementUnits::storedDistance)
        val error = when {
            interval == null || interval <= 0.0 -> "invalid_interval"
            odometer == null || odometer < 0.0 -> "invalid_odometer"
            else -> null
        }
        if (error != null || interval == null || odometer == null) {
            return TaskBuild.Invalid(error ?: "invalid_interval")
        }
        return TaskBuild.Ready(
            MaintenanceTask(
                title = title,
                startDate = draft.startDate,
                reminderType = MaintenanceReminderType.MILES,
                intervalMiles = interval,
                odometerAtStart = odometer,
            ),
        )
    }

    private fun dateTask(draft: TaskDraft, title: String): TaskBuild {
        val repeatRaw = draft.repeatEveryDays.trim()
        val repeatDays = if (repeatRaw.isEmpty()) {
            null
        } else {
            repeatRaw.toIntOrNull()?.takeIf { it in 1..MAX_REPEAT_DAYS }
        }
        val error = when {
            draft.dueDate.isBlank() -> "invalid_due_date"
            repeatRaw.isNotEmpty() && repeatDays == null -> "invalid_repeat"
            else -> null
        }
        if (error != null) return TaskBuild.Invalid(error)
        val odometer = DecimalInput.parse(draft.odometerAtStart)?.let(MeasurementUnits::storedDistance)
        return TaskBuild.Ready(
            MaintenanceTask(
                title = title,
                startDate = draft.startDate,
                reminderType = MaintenanceReminderType.DATE,
                dueDate = draft.dueDate,
                repeatIntervalDays = repeatDays,
                odometerAtStart = odometer,
            ),
        )
    }

    private fun eitherTask(draft: TaskDraft, title: String): TaskBuild {
        val interval = DecimalInput.parse(draft.intervalMiles)?.let(MeasurementUnits::storedDistance)
        val odometer = DecimalInput.parse(draft.odometerAtStart)?.let(MeasurementUnits::storedDistance)
        val repeatRaw = draft.repeatEveryDays.trim()
        val repeatDays = if (repeatRaw.isEmpty()) {
            null
        } else {
            repeatRaw.toIntOrNull()?.takeIf { it in 1..MAX_REPEAT_DAYS }
        }
        val hasMiles = interval != null && interval > 0.0
        val hasDate = draft.dueDate.isNotBlank()
        val error = eitherError(draft, hasMiles, odometer, repeatRaw, repeatDays)
        if (error != null) return TaskBuild.Invalid(error)
        return TaskBuild.Ready(
            MaintenanceTask(
                title = title,
                startDate = draft.startDate,
                reminderType = MaintenanceReminderType.MILES_OR_DATE,
                intervalMiles = if (hasMiles) interval else null,
                odometerAtStart = if (hasMiles) odometer else odometer?.takeIf { it >= 0.0 },
                dueDate = draft.dueDate.takeIf { hasDate },
                repeatIntervalDays = repeatDays,
            ),
        )
    }

    private fun eitherError(
        draft: TaskDraft,
        hasMiles: Boolean,
        odometer: Double?,
        repeatRaw: String,
        repeatDays: Int?,
    ): String? = when {
        !hasMiles && draft.dueDate.isBlank() -> "invalid_due_date"
        draft.intervalMiles.isNotBlank() && !hasMiles -> "invalid_interval"
        hasMiles && (odometer == null || odometer < 0.0) -> "invalid_odometer"
        repeatRaw.isNotEmpty() && repeatDays == null -> "invalid_repeat"
        else -> null
    }
}

internal fun formatStoredMiles(miles: Double, metric: Boolean): String {
    val shown = MeasurementUnits.displayDistance(miles, metric)
    return String.format(Locale.US, "%.0f", shown)
}

internal fun ArchiveDraft.Companion.fromVisit(entries: List<MaintenanceArchiveEntry>): ArchiveDraft {
    val ordered = entries.sortedBy { it.id }
    val first = ordered.first()
    val photo = ordered.firstOrNull { !it.photoPath.isNullOrBlank() }?.photoPath
    return ArchiveDraft(
        serviceName = ordered.firstOrNull { it.serviceName.isNotBlank() }?.serviceName.orEmpty(),
        serviceDate = first.serviceDate,
        lines = ordered.map { line ->
            ArchiveLineDraft(
                description = line.description,
                amount = if (line.amount.cents == 0L) "" else line.amount.formatPlain(),
            )
        }.ifEmpty { listOf(ArchiveLineDraft()) },
        photoPath = photo,
        ocrText = ordered.firstOrNull { !it.ocrText.isNullOrBlank() }?.ocrText,
        odometer = first.odometerMiles?.let {
            formatStoredMiles(it, com.truckerload.domain.units.DisplayUnits.isMetric)
        }.orEmpty(),
        notes = ordered.firstOrNull { !it.notes.isNullOrBlank() }?.notes.orEmpty(),
        category = ordered.firstOrNull { !it.category.isNullOrBlank() }?.category.orEmpty(),
        editingIds = ordered.map { it.id },
        originalPhotoPath = photo,
        preservedCreatedAt = first.createdAt,
    )
}
