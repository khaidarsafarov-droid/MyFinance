package com.truckerload.domain.maintenance

import com.truckerload.domain.model.MaintenanceReminderType
import com.truckerload.domain.model.MaintenanceTask
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToLong

/** "Done", snooze and odometer checks for a reminder. Same rules on iOS. */
object MaintenanceActions {

    /** Snooze pushes the target 7 days and/or 500 mi past the later of the target and now. */
    const val SNOOZE_DAYS = 7L
    const val SNOOZE_MILES = 500L

    /** "Differs from the estimate by more than" this many miles → warning (save still allowed). */
    const val FAR_FROM_ESTIMATE_MILES = 50_000L

    private const val ISO_DATE_LENGTH = 10
    private val iso = DateTimeFormatter.ISO_LOCAL_DATE

    enum class OdometerWarning {
        /** Lower than the odometer of this reminder's previous service. */
        BELOW_PREVIOUS,

        /** More than 50,000 mi away from the estimate. */
        FAR_FROM_ESTIMATE,
    }

    fun canSchedule(task: MaintenanceTask): Boolean = task.hasMileTarget || task.intervalDays != null

    fun odometerWarnings(entered: Long?, previous: Long?, estimate: Long?): Set<OdometerWarning> {
        if (entered == null) return emptySet()
        val out = LinkedHashSet<OdometerWarning>()
        if (previous != null && previous > 0L && entered < previous) out += OdometerWarning.BELOW_PREVIOUS
        if (estimate != null && estimate > 0L && abs(entered - estimate) > FAR_FROM_ESTIMATE_MILES) {
            out += OdometerWarning.FAR_FROM_ESTIMATE
        }
        return out
    }

    /**
     * After "Done". With [schedule] the same reminder starts its next cycle from the entered
     * [odometer] and [doneDate]: next mileage target = odometer + mile interval, next date =
     * done date + day interval. Without it (or with nothing to repeat) the reminder is completed.
     * [nowMillis] becomes the service moment so only loads finished after it count.
     */
    fun complete(
        task: MaintenanceTask,
        doneDate: LocalDate,
        odometer: Long?,
        schedule: Boolean,
        nowMillis: Long,
    ): MaintenanceTask {
        if (!schedule || !canSchedule(task)) {
            return task.copy(
                isCompleted = true,
                completedAt = nowMillis,
                notifiedAt = task.notifiedAt ?: nowMillis,
                updatedAt = nowMillis,
            )
        }
        val days = task.intervalDays
        val nextDue = when {
            days != null -> doneDate.plusDays(days.toLong()).format(iso)
            else -> null
        }
        return task.copy(
            startDate = doneDate.format(iso),
            createdAt = nowMillis,
            odometerAtStart = odometer?.toDouble() ?: task.odometerAtStart,
            dueDate = nextDue,
            snoozeMiles = 0L,
            reminderType = if (task.hasMileTarget) MaintenanceReminderType.MILES else MaintenanceReminderType.DATE,
            isCompleted = false,
            completedAt = nowMillis,
            notifiedAt = null,
            updatedAt = nowMillis,
        )
    }

    /** Next mileage target after "Done" at [odometer]. */
    fun nextTargetOdometer(task: MaintenanceTask, odometer: Long): Long? =
        task.intervalMiles?.takeIf { it > 0.0 }?.let { odometer + it.roundToLong() }

    /**
     * Snooze: date target → max(target date, today) + 7 days; mileage target →
     * max(target, current odometer) + 500 mi, kept in [MaintenanceTask.snoozeMiles] until the next "Done".
     */
    fun snooze(task: MaintenanceTask, currentOdometer: Long?, today: LocalDate, nowMillis: Long): MaintenanceTask {
        var next = task
        if (task.hasMileTarget) {
            val plain = (task.odometerAtStart ?: 0.0).roundToLong() + (task.intervalMiles ?: 0.0).roundToLong()
            val target = plain + task.snoozeMiles
            val pushed = maxOf(target, currentOdometer ?: target) + SNOOZE_MILES
            next = next.copy(snoozeMiles = pushed - plain)
        }
        val due = task.dueDate?.let { runCatching { LocalDate.parse(it.take(ISO_DATE_LENGTH), iso) }.getOrNull() }
        if (due != null) {
            next = next.copy(dueDate = maxOf(due, today).plusDays(SNOOZE_DAYS).format(iso))
        }
        return next.copy(notifiedAt = null, updatedAt = nowMillis)
    }
}
