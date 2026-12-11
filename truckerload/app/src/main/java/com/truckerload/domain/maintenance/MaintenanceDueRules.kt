package com.truckerload.domain.maintenance

import com.truckerload.domain.maintenance.MaintenanceMileageUseCase.ServiceMiles
import com.truckerload.domain.model.MaintenanceDueState
import com.truckerload.domain.model.MaintenanceProgress
import com.truckerload.domain.model.MaintenanceReminderType
import com.truckerload.domain.model.MaintenanceTask
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.roundToLong

/**
 * Due rules shared by the screen, the summary card and notifications (same on iOS).
 *
 * - Mileage target = odometer at last service + mile interval (+ snoozed miles).
 * - Date target = the reminder's due date (last service date + day interval when it repeats).
 * - Overdue ("due now") when the mileage target **or** the date target is reached, whichever
 *   comes first.
 * - Due soon when not overdue and ≤ [SOON_MILES] mi or ≤ [SOON_DAYS] days are left.
 */
object MaintenanceDueRules {

    const val SOON_MILES = 1_000L
    const val SOON_DAYS = 14L
    private const val ISO_DATE_LENGTH = 10

    private val iso = DateTimeFormatter.ISO_LOCAL_DATE

    @Suppress("LongMethod", "CyclomaticComplexMethod")
    fun progress(
        task: MaintenanceTask,
        counted: ServiceMiles,
        today: LocalDate,
        currentOdometer: Long? = null,
    ): MaintenanceProgress {
        val base = (task.odometerAtStart ?: 0.0).roundToLong().coerceAtLeast(0L)
        val interval = (task.intervalMiles ?: 0.0).roundToLong().coerceAtLeast(0L)
        val tracksMiles = task.reminderType == MaintenanceReminderType.MILES || interval > 0L
        val current = currentOdometer ?: (base + counted.miles.coerceAtLeast(0L))
        val driven = if (currentOdometer != null) {
            (currentOdometer - base).coerceAtLeast(0L)
        } else {
            counted.miles.coerceAtLeast(0L)
        }
        val target = base + interval + if (interval > 0L) task.snoozeMiles.coerceAtLeast(0L) else 0L
        val signedLeft = target - current
        val hasMiles = interval > 0L
        val milesDue = hasMiles && signedLeft <= 0L
        val milesSoon = hasMiles && signedLeft <= SOON_MILES
        val milesFraction = if (hasMiles) {
            (driven.toDouble() / (target - base).toDouble()).toFloat().coerceIn(0f, 1f)
        } else {
            null
        }

        val due = parseDate(task.dueDate)
        val daysLeft = due?.let { ChronoUnit.DAYS.between(today, it) }
        val dateDue = due != null && !today.isBefore(due)
        val dateSoon = daysLeft != null && daysLeft <= SOON_DAYS
        val dateFraction = due?.let { dateFraction(parseDate(task.startDate), it, today) }

        val isDue = milesDue || dateDue
        val state = when {
            isDue -> MaintenanceDueState.OVERDUE
            milesSoon || dateSoon -> MaintenanceDueState.DUE_SOON
            else -> MaintenanceDueState.OK
        }
        val fraction = listOfNotNull(milesFraction, dateFraction).maxOrNull() ?: 0f
        return MaintenanceProgress(
            task = task,
            milesDrivenSinceStart = if (tracksMiles) driven.toDouble() else 0.0,
            estimatedOdometer = when {
                tracksMiles -> current.toDouble()
                currentOdometer != null -> currentOdometer.toDouble()
                else -> task.odometerAtStart
            },
            targetOdometer = if (tracksMiles) target.toDouble() else null,
            milesRemaining = if (tracksMiles) signedLeft.coerceAtLeast(0L).toDouble() else null,
            daysRemaining = daysLeft,
            isDue = isDue,
            loadsCounted = if (tracksMiles) counted.loadCount else 0,
            progressFraction = if (task.reminderType == MaintenanceReminderType.DATE && !hasMiles) {
                dateFraction ?: 0f
            } else {
                fraction
            },
            milesOverdue = if (hasMiles) (-signedLeft).coerceAtLeast(0L).toDouble() else null,
            targetDate = due?.format(iso),
            dueState = state,
        )
    }

    /** Most urgent first: overdue, then due soon, then the one closest to its target. */
    fun mostUrgent(items: List<MaintenanceProgress>): MaintenanceProgress? =
        items.filter { !it.task.isCompleted }.sortedWith(urgencyOrder).firstOrNull()

    val urgencyOrder: Comparator<MaintenanceProgress> =
        compareByDescending<MaintenanceProgress> { it.dueState.ordinal }
            .thenByDescending { it.progressFraction }
            .thenBy { it.task.id }

    @Suppress("ReturnCount")
    private fun dateFraction(start: LocalDate?, due: LocalDate, today: LocalDate): Float {
        if (!today.isBefore(due)) return 1f
        val from = start ?: return 0f
        val total = ChronoUnit.DAYS.between(from, due)
        if (total <= 0L) return 0f
        val elapsed = ChronoUnit.DAYS.between(from, today).coerceAtLeast(0L)
        return (elapsed.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    }

    @Suppress("ReturnCount")
    private fun parseDate(raw: String?): LocalDate? {
        val text = raw?.trim()?.take(ISO_DATE_LENGTH) ?: return null
        if (text.length < ISO_DATE_LENGTH) return null
        return runCatching { LocalDate.parse(text, iso) }.getOrNull()
    }
}
