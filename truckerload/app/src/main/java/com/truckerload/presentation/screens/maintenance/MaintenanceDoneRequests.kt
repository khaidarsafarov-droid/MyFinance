package com.truckerload.presentation.screens.maintenance

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * "Done" tapped on a reminder notification: the app opens Maintenance and shows the service
 * sheet for this reminder. Process-wide so it survives the activity handing over the intent.
 */
object MaintenanceDoneRequests {
    private val pending = MutableStateFlow<Long?>(null)
    val requests: StateFlow<Long?> = pending.asStateFlow()

    fun request(taskId: Long) {
        if (taskId > 0L) pending.value = taskId
    }

    fun consume(taskId: Long) {
        pending.compareAndSet(taskId, null)
    }
}
