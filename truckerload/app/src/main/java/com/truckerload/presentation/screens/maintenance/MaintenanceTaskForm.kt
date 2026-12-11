package com.truckerload.presentation.screens.maintenance

import com.truckerload.domain.model.MaintenanceReminderType
import com.truckerload.domain.model.MaintenanceTask

/** Validates the reminder sheet and builds the reminder (new or edited). Pure, unit-tested. */
internal object MaintenanceTaskForm {

    const val MAX_DAYS = 3_650

    sealed interface Result {
        data class Ok(val task: MaintenanceTask) : Result

        data class Error(val key: String) : Result
    }

    @Suppress("ReturnCount", "CyclomaticComplexMethod")
    fun build(
        draft: TaskDraft,
        existing: MaintenanceTask?,
        metric: Boolean,
        nowMillis: Long = System.currentTimeMillis(),
    ): Result {
        val title = draft.title.trim()
        if (title.isBlank()) return Result.Error("empty_title")
        val milesRaw = draft.intervalMiles.trim()
        val miles = if (milesRaw.isEmpty()) null else DistanceInput.toMiles(milesRaw, metric)
        if (milesRaw.isNotEmpty() && (miles == null || miles <= 0L)) return Result.Error("invalid_interval")
        val daysRaw = draft.intervalDays.trim()
        val days = if (daysRaw.isEmpty()) null else daysRaw.toIntOrNull()?.takeIf { it in 1..MAX_DAYS }
        if (daysRaw.isNotEmpty() && days == null) return Result.Error("invalid_repeat")
        val odoRaw = draft.odometerAtStart.trim()
        val odo = if (odoRaw.isEmpty()) null else DistanceInput.toMiles(odoRaw, metric)
        if (odoRaw.isNotEmpty() && odo == null) return Result.Error("invalid_odometer")
        if (miles != null && (odo == null || odo <= 0L)) return Result.Error("invalid_odometer")
        val due = draft.effectiveDueDate()
        if (miles == null && due == null) return Result.Error("no_target")
        val base = existing ?: MaintenanceTask(
            title = title,
            startDate = draft.startDate,
            reminderType = MaintenanceReminderType.MILES,
            createdAt = nowMillis,
            updatedAt = nowMillis,
        )
        return Result.Ok(
            base.copy(
                title = title,
                startDate = draft.startDate,
                reminderType = if (miles != null) MaintenanceReminderType.MILES else MaintenanceReminderType.DATE,
                intervalMiles = miles?.toDouble(),
                repeatIntervalDays = days,
                odometerAtStart = odo?.toDouble(),
                dueDate = due,
                // Edited intervals start fresh: no leftover snooze.
                snoozeMiles = existing?.takeIf { it.intervalMiles == miles?.toDouble() }?.snoozeMiles ?: 0L,
                notifiedAt = null,
                updatedAt = nowMillis,
            ),
        )
    }
}

/** Quick-add templates on the empty reminders card. */
@Suppress("MagicNumber")
enum class QuickReminder(val miles: Long?, val days: Int?) {
    OIL(15_000L, null),
    DOT(null, 365),
    TIRES(null, null),
}
