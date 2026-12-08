package com.truckerload.domain.maintenance

import com.truckerload.domain.maintenance.MaintenanceReminderPlanner.FireState
import com.truckerload.domain.model.MaintenanceTask
import java.time.LocalDate

/**
 * On-screen "Done" and the notification action both go through
 * [MaintenanceReminderPlanner.afterDone]. A repeating reminder rolls forward.
 * A one-shot reminder is closed. [confirmedOdometer] is the reading the driver
 * typed (miles). When it is missing, the journal estimate is used.
 */
object MaintenanceCompletion {

    data class Outcome(val task: MaintenanceTask, val fireState: FireState)

    data class Request(
        val task: MaintenanceTask,
        val state: FireState,
        val today: LocalDate,
        val estimatedOdometer: Double?,
        val confirmedOdometer: Double?,
        val nowMillis: Long,
    )

    fun apply(request: Request): Outcome {
        val reading = request.confirmedOdometer?.takeIf { it.isFinite() && it >= 0.0 }
            ?: request.estimatedOdometer
        val (updated, nextState) = MaintenanceReminderPlanner.afterDone(
            task = request.task,
            state = MaintenanceReminderPlanner.effectiveState(request.task, request.state),
            today = request.today,
            estimatedOdometer = reading,
            nowMillis = request.nowMillis,
        )
        return Outcome(updated, nextState)
    }
}
