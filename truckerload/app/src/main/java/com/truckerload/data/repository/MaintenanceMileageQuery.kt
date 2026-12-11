package com.truckerload.data.repository

import com.truckerload.data.local.dao.LoadDao
import com.truckerload.domain.maintenance.MaintenanceMileageUseCase
import com.truckerload.domain.maintenance.MaintenanceMileageUseCase.ServiceMiles
import com.truckerload.domain.model.MaintenanceProgress
import com.truckerload.domain.model.MaintenanceReminderType
import com.truckerload.domain.model.MaintenanceTask
import java.time.Instant
import java.time.ZoneId

/**
 * ТО progress with the miles summed in SQL ([LoadDao.sumServiceMiles]) instead of
 * reading every load into memory. Same numbers as [MaintenanceMileageUseCase.progressForTask].
 */
internal object MaintenanceMileageQuery {

    suspend fun serviceMiles(
        loadDao: LoadDao,
        service: MaintenanceMileageUseCase.ServiceMoment,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): ServiceMiles {
        val window = MaintenanceMileageUseCase.serviceWindow(service, nowMillis, zoneId)
        val agg = loadDao.sumServiceMiles(
            serviceAtMillis = window.serviceAtMillis,
            serviceDay = window.serviceDay,
            serviceDayEndMillis = window.serviceDayEndMillis,
            today = window.today,
            nowMillis = window.nowMillis,
            maxLoadMiles = window.maxLoadMiles,
        )
        return ServiceMiles(agg.miles, agg.loadCount)
    }

    suspend fun progress(
        loadDao: LoadDao,
        task: MaintenanceTask,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): MaintenanceProgress {
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val counted = if (task.reminderType == MaintenanceReminderType.MILES) {
            serviceMiles(loadDao, MaintenanceMileageUseCase.serviceMoment(task, zoneId), nowMillis, zoneId)
        } else {
            ServiceMiles(0L, 0)
        }
        return MaintenanceMileageUseCase.progressForTask(task, counted, today)
    }
}
