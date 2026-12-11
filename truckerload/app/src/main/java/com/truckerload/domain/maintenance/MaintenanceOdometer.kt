package com.truckerload.domain.maintenance

import com.truckerload.domain.maintenance.MaintenanceMileageUseCase.ServiceMoment
import com.truckerload.domain.model.MaintenanceArchiveEntry
import com.truckerload.domain.model.MaintenanceTask
import com.truckerload.domain.model.OdometerCalibration
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToLong

/**
 * One odometer for the truck.
 *
 * Every real reading is an anchor: the "Update odometer" calibration, the odometer saved on a
 * service visit (also the one typed in "Done"), and the odometer typed on a reminder. The
 * estimate is the **newest** anchor plus the miles of loads finished after its moment (the same
 * finished-load rule as [MaintenanceMileageUseCase.countsAfterService]).
 */
object MaintenanceOdometer {

    data class Anchor(val value: Long, val moment: ServiceMoment)

    fun calibrationMoment(calibration: OdometerCalibration, zoneId: ZoneId = ZoneId.systemDefault()): ServiceMoment {
        val day = Instant.ofEpochMilli(calibration.at).atZone(zoneId).toLocalDate().toString()
        return MaintenanceMileageUseCase.serviceMoment(day, calibration.at, zoneId)
    }

    fun anchors(
        tasks: List<MaintenanceTask>,
        archive: List<MaintenanceArchiveEntry>,
        calibration: OdometerCalibration?,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): List<Anchor> {
        val out = ArrayList<Anchor>()
        calibration?.takeIf { it.value > 0L }?.let { out += Anchor(it.value, calibrationMoment(it, zoneId)) }
        archive.filter { (it.odometer ?: 0L) > 0L }
            .groupBy { it.createdAt }
            .forEach { (_, rows) ->
                val row = rows.first()
                out += Anchor(
                    row.odometer ?: 0L,
                    MaintenanceMileageUseCase.serviceMoment(row.serviceDate, row.createdAt, zoneId),
                )
            }
        tasks.forEach { task ->
            val odo = task.odometerAtStart?.takeIf { it.isFinite() && it > 0.0 }?.roundToLong() ?: return@forEach
            out += Anchor(odo, MaintenanceMileageUseCase.serviceMoment(task, zoneId))
        }
        return out
    }

    /** The newest reading; on a tie the calibration wins, then visits, then reminders. */
    fun latest(anchors: List<Anchor>): Anchor? {
        var best: Anchor? = null
        for (anchor in anchors) {
            val current = best
            if (current == null || anchor.moment.atMillis > current.moment.atMillis) best = anchor
        }
        return best
    }

    /** Estimated odometer now: anchor value + miles of loads finished after the anchor. */
    fun estimate(
        anchor: Anchor,
        counted: MaintenanceMileageUseCase.ServiceMiles,
    ): Long = anchor.value + counted.miles.coerceAtLeast(0L)

    /** Same as [estimate] for in-memory loads (tests and the list path). */
    fun estimate(
        anchor: Anchor,
        loads: List<MaintenanceMileageUseCase.LoadInput>,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Long {
        val snap = MaintenanceMileageUseCase.calculate(0L, 0L, anchor.moment, loads, nowMillis, zoneId)
        return anchor.value + snap.milesSinceService
    }
}
