package com.truckerload.data.repository

import com.truckerload.data.local.AppDatabase
import com.truckerload.data.local.dao.LoadDao
import com.truckerload.data.local.toDomain
import com.truckerload.domain.maintenance.MaintenanceMileageUseCase
import com.truckerload.domain.maintenance.MaintenanceMileageUseCase.ServiceMiles
import com.truckerload.domain.maintenance.MaintenanceOdometer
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
        val counted = if (task.reminderType == MaintenanceReminderType.MILES || task.hasMileTarget) {
            serviceMiles(loadDao, MaintenanceMileageUseCase.serviceMoment(task, zoneId), nowMillis, zoneId)
        } else {
            ServiceMiles(0L, 0)
        }
        return MaintenanceMileageUseCase.progressForTask(task, counted, today)
    }

    /** The truck's newest real reading and the estimate from it (null when nothing was typed yet). */
    data class OdometerEstimate(val anchor: MaintenanceOdometer.Anchor, val value: Long, val loadsCounted: Int)

    suspend fun odometerEstimate(
        db: AppDatabase,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): OdometerEstimate? {
        val dao = db.maintenanceDao()
        val anchors = MaintenanceOdometer.anchors(
            tasks = dao.getAllTasksOnce().map { it.toDomain() },
            archive = dao.getAllArchiveOnce().map { it.toDomain() },
            calibration = dao.getCalibration()?.toDomain(),
            zoneId = zoneId,
        )
        val anchor = MaintenanceOdometer.latest(anchors) ?: return null
        val counted = serviceMiles(db.loadDao(), anchor.moment, nowMillis, zoneId)
        return OdometerEstimate(anchor, MaintenanceOdometer.estimate(anchor, counted), counted.loadCount)
    }

    /**
     * Progress of every task against one truck odometer: a mileage reminder uses the estimate
     * from the newest real reading (calibration, a visit's odometer or a reminder's odometer).
     */
    suspend fun progressAll(
        db: AppDatabase,
        tasks: List<MaintenanceTask>,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): List<MaintenanceProgress> {
        val estimate = odometerEstimate(db, nowMillis, zoneId)
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        return tasks.map { task -> progressWith(db.loadDao(), task, estimate, today, nowMillis, zoneId) }
    }

    @Suppress("LongParameterList")
    private suspend fun progressWith(
        loadDao: LoadDao,
        task: MaintenanceTask,
        estimate: OdometerEstimate?,
        today: java.time.LocalDate,
        nowMillis: Long,
        zoneId: ZoneId,
    ): MaintenanceProgress {
        val own = MaintenanceMileageUseCase.serviceMoment(task, zoneId)
        val useTruck = estimate != null && estimate.anchor.moment.atMillis >= own.atMillis
        if (useTruck) {
            val counted = ServiceMiles(0L, estimate?.loadsCounted ?: 0)
            return MaintenanceMileageUseCase.progressForTask(task, counted, today, estimate?.value)
        }
        val counted = if (task.reminderType == MaintenanceReminderType.MILES || task.hasMileTarget) {
            serviceMiles(loadDao, own, nowMillis, zoneId)
        } else {
            ServiceMiles(0L, 0)
        }
        return MaintenanceMileageUseCase.progressForTask(task, counted, today)
    }
}
