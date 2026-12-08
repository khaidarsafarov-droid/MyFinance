package com.truckerload.domain.maintenance

import com.truckerload.domain.model.MaintenanceProgress
import com.truckerload.domain.model.MaintenanceTask
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.roundToLong

/**
 * Miles-or-date progress. The reminder is due when either clock is up,
 * and soon when either clock is inside the amber band and neither is due.
 */
internal object MaintenanceEitherProgress {

    private val iso = DateTimeFormatter.ISO_LOCAL_DATE

    fun progress(
        task: MaintenanceTask,
        counted: MaintenanceMileageUseCase.ServiceMiles,
        today: LocalDate,
    ): MaintenanceProgress {
        val miles = miles(task, counted)
        val date = date(task, today)
        val isDue = miles.due || date.due
        return MaintenanceProgress(
            task = task,
            milesDrivenSinceStart = miles.driven.toDouble(),
            estimatedOdometer = miles.estimated(task),
            targetOdometer = miles.targetReading(),
            milesRemaining = miles.remainingReading(),
            daysRemaining = date.daysLeft,
            isDue = isDue,
            loadsCounted = if (miles.interval > 0L) counted.loadCount else 0,
            progressFraction = maxOf(milesFraction(miles), dateFraction(task, date)),
            isDueSoon = !isDue && (miles.soon() || MaintenanceDue.dateSoon(date.due, date.daysLeft)),
        )
    }

    private data class Miles(
        val interval: Long,
        val driven: Long,
        val target: Long,
        val current: Long,
        val remaining: Long,
        val due: Boolean,
    ) {
        fun estimated(task: MaintenanceTask): Double? =
            if (interval > 0L) current.toDouble() else task.odometerAtStart

        fun targetReading(): Double? = if (interval > 0L) target.toDouble() else null

        fun remainingReading(): Double? = if (interval > 0L) remaining.toDouble() else null

        fun soon(): Boolean = MaintenanceDue.milesSoon(due, remaining, interval)
    }

    private data class DateClock(val due: Boolean, val daysLeft: Long?)

    private fun miles(task: MaintenanceTask, counted: MaintenanceMileageUseCase.ServiceMiles): Miles {
        val interval = (task.intervalMiles ?: 0.0).roundToLong().coerceAtLeast(0L)
        val base = (task.odometerAtStart ?: 0.0).roundToLong().coerceAtLeast(0L)
        val driven = if (interval > 0L) counted.miles.coerceAtLeast(0L) else 0L
        val target = if (interval > 0L) base + interval else base
        val current = base + driven
        return Miles(
            interval = interval,
            driven = driven,
            target = target,
            current = current,
            remaining = (target - current).coerceAtLeast(0L),
            due = interval > 0L && current >= target,
        )
    }

    private fun date(task: MaintenanceTask, today: LocalDate): DateClock {
        val due = task.dueDate?.let { runCatching { LocalDate.parse(it.take(ISO_DATE_LENGTH), iso) }.getOrNull() }
        val daysLeft = due?.let { ChronoUnit.DAYS.between(today, it) }
        return DateClock(due = due != null && !today.isBefore(due), daysLeft = daysLeft)
    }

    private fun milesFraction(miles: Miles): Float =
        if (miles.interval > 0L) (miles.driven.toFloat() / miles.interval.toFloat()).coerceIn(0f, 1f) else 0f

    private fun dateFraction(task: MaintenanceTask, date: DateClock): Float {
        val repeat = (task.repeatIntervalDays ?: 0).coerceAtLeast(0)
        val daysLeft = date.daysLeft
        return when {
            date.due -> 1f
            daysLeft != null && repeat > 0 -> (1f - daysLeft.toFloat() / repeat.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }
    }

    private const val ISO_DATE_LENGTH = 10
}
