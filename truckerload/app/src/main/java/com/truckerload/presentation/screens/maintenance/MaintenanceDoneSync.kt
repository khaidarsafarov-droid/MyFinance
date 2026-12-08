package com.truckerload.presentation.screens.maintenance

import android.content.Context
import com.truckerload.data.local.AppDatabase
import com.truckerload.domain.maintenance.MaintenanceCompletion
import com.truckerload.sync.MaintenanceAlarmStore
import com.truckerload.sync.MaintenanceReminderCoordinator
import com.truckerload.sync.MaintenanceReminderNotifier

/**
 * Writes the planner state produced by on-screen Done, drops the shade
 * notification, and asks the coordinator to arm the next cycle.
 */
internal object MaintenanceDoneSync {
    fun publish(context: Context, outcome: MaintenanceCompletion.Outcome) {
        val app = context.applicationContext
        val userId = AppDatabase.currentUserIdOrNull()
        if (userId != null) {
            val store = MaintenanceAlarmStore(app)
            val saved = store.read(userId)
            val states = saved.states + (outcome.task.id to outcome.fireState)
            store.write(userId, saved.copy(states = states))
            MaintenanceReminderNotifier.cancel(app, userId, outcome.task.id)
        }
        MaintenanceReminderCoordinator.enqueue(app)
    }
}
