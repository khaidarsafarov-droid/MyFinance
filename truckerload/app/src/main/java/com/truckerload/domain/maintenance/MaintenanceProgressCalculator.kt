package com.truckerload.domain.maintenance

import com.truckerload.domain.model.MaintenanceProgress
import com.truckerload.domain.model.MaintenanceReminderType
import com.truckerload.domain.model.MaintenanceTask
import java.time.LocalDate

/**
 * Thin wrapper kept for notifications / callers that already use this name.
 * Miles math lives in [MaintenanceMileageUseCase].
 */
object MaintenanceProgressCalculator {

    fun progress(
        task: MaintenanceTask,
        milesDrivenSinceStart: Double,
        today: LocalDate = LocalDate.now(),
        loadsCounted: Int = 0,
    ): MaintenanceProgress {
        // Legacy path: the caller already summed the miles driven since the service.
        val counted = if (task.reminderType == MaintenanceReminderType.MILES) {
            MaintenanceMileageUseCase.ServiceMiles(
                MaintenanceMileageUseCase.milesAsLong(milesDrivenSinceStart),
                loadsCounted,
            )
        } else {
            MaintenanceMileageUseCase.ServiceMiles(0L, 0)
        }
        return MaintenanceMileageUseCase.progressForTask(task, counted, today)
    }

    fun shouldNotify(progress: MaintenanceProgress): Boolean {
        if (progress.task.isCompleted) return false
        if (progress.task.notifiedAt != null) return false
        return progress.isDue
    }
}
