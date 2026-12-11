package com.truckerload.domain.maintenance

import com.truckerload.domain.model.MaintenanceProgress
import com.truckerload.domain.model.MaintenanceReminderType
import com.truckerload.domain.model.MaintenanceTask
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.roundToLong

/**
 * ТО mileage from journal loads.
 *
 * Formulas (all [Long] arithmetic — never string concat):
 * - targetOdometer = baseOdometer + targetInterval
 * - milesSinceService = Σ load.miles over loads that were **finished after the service moment**
 *   (see [countsAfterService])
 * - currentOdometer = baseOdometer + milesSinceService
 * - remainingMiles = targetOdometer - currentOdometer
 *
 * Field mapping on [MaintenanceTask]:
 * - service moment → [serviceMoment] (startDate + createdAt)
 * - baseOdometer → odometerAtStart
 * - targetInterval → intervalMiles
 *
 * [baseOdometer] is the reading **at the service moment**. So a load that was already finished
 * before the service (even on the same calendar day) is already inside that reading and must not
 * be counted again, and a load that is not finished yet (tomorrow's pickup, a trip still on the
 * road) has not been driven yet.
 */
object MaintenanceMileageUseCase {

    private val iso = DateTimeFormatter.ISO_LOCAL_DATE

    /** Ignore single-load outliers (corrupt / non-mile values). */
    const val MAX_PLAUSIBLE_LOAD_MILES = 15_000L

    data class LoadInput(
        val tripId: String,
        val id: String,
        val miles: Double,
        val date: String,
        val actualFinishDate: String? = null,
        val lastDelMillis: Long? = null,
    )

    data class MileageSnapshot(
        val targetOdometer: Long,
        val totalDrivenMiles: Long,
        val currentOdometer: Long,
        val remainingMiles: Long,
        val milesSinceService: Long,
        val loadCount: Int,
        val isUrgent: Boolean,
        val progressFraction: Float,
    )

    /**
     * The instant a service happened, plus the bounds of its calendar day.
     * [dayIso]..[dayEndMillis] is the service's local day; [atMillis] lies inside it.
     */
    data class ServiceMoment(val atMillis: Long, val dayIso: String, val dayEndMillis: Long)

    /**
     * The service moment of [task]. The task keeps the exact time it was added (or last marked
     * done) in `createdAt`; `startDate` is the day the driver picked.
     * - startDate is the local day of createdAt → the exact createdAt time.
     * - any other day (back-dated, future-dated, or an old date-only record) → the **end** of that
     *   day. The safe fallback: only loads finished on a later day count.
     */
    @Suppress("MaxLineLength")
    fun serviceMoment(startDate: String, createdAtMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): ServiceMoment {
        val createdDay = Instant.ofEpochMilli(createdAtMillis).atZone(zoneId).toLocalDate()
        val day = runCatching { LocalDate.parse(startDate.trim().take(10), iso) }.getOrNull() ?: createdDay
        val dayEnd = day.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val at = if (day == createdDay) createdAtMillis else dayEnd - 1L
        return ServiceMoment(at, day.format(iso), dayEnd)
    }

    fun serviceMoment(task: MaintenanceTask, zoneId: ZoneId = ZoneId.systemDefault()): ServiceMoment =
        serviceMoment(task.startDate, task.createdAt, zoneId)

    fun milesAsLong(raw: Double): Long {
        if (!raw.isFinite() || raw <= 0.0) return 0L
        return raw.roundToLong().coerceAtMost(MAX_PLAUSIBLE_LOAD_MILES)
    }

    /**
     * True when [load] was **completed after** [service] and already by [nowMillis].
     * - Finish day typed by the driver ([LoadInput.actualFinishDate]): counts when that day is after the
     *   service day and not after today. On the service day itself it counts only when the last
     *   delivery time is known and lies after the service moment on that same day.
     * - Otherwise the last delivery instant: counts when `service < lastDel <= now`.
     * - Otherwise only the filing date: counts when it is after the service day and not after today.
     * A load still in progress, or one that has not started, never counts.
     */
    @Suppress("MaxLineLength")
    fun countsAfterService(load: LoadInput, service: ServiceMoment, nowMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): Boolean {
        val todayIso = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate().format(iso)
        val lastDel = load.lastDelMillis?.takeIf { it > 0L }
        val finishDay = load.actualFinishDate?.trim()?.takeIf { it.length >= 10 }?.take(10)
        val dateOnlyDay = load.date.takeIf { it.length >= 10 }?.take(10)
        return when {
            finishDay != null && finishDay > service.dayIso -> finishDay <= todayIso

            finishDay != null ->
                finishDay == service.dayIso &&
                    lastDel != null && lastDel > service.atMillis && lastDel < service.dayEndMillis

            lastDel != null -> lastDel > service.atMillis && lastDel <= nowMillis

            dateOnlyDay != null -> dateOnlyDay > service.dayIso && dateOnlyDay <= todayIso

            else -> false
        }
    }

    /**
     * @param service the moment of the ТО / odometer snapshot, see [serviceMoment]
     * @param nowMillis loads that finish after this instant are not counted yet
     */
    @Suppress("LongParameterList")
    fun calculate(
        baseOdometer: Long,
        targetInterval: Long,
        service: ServiceMoment,
        loads: List<LoadInput>,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): MileageSnapshot {
        val seen = LinkedHashSet<String>()
        var totalDrivenMiles = 0L
        var loadCount = 0

        for (load in loads) {
            val miles = milesAsLong(load.miles)
            if (miles <= 0L) continue
            if (!countsAfterService(load, service, nowMillis, zoneId)) continue

            val key = load.tripId.ifBlank { load.id }
            if (!seen.add(key)) continue

            totalDrivenMiles += miles
            loadCount++
        }

        return snapshot(baseOdometer, targetInterval, ServiceMiles(totalDrivenMiles, loadCount))
    }

    /** Miles counted since a service moment and how many loads gave them. */
    data class ServiceMiles(val miles: Long, val loadCount: Int)

    /** The bounds [LoadDao.sumServiceMiles] binds; same rule as [countsAfterService]. */
    data class ServiceWindow(
        val serviceAtMillis: Long,
        val serviceDay: String,
        val serviceDayEndMillis: Long,
        val today: String,
        val nowMillis: Long,
        val maxLoadMiles: Long = MAX_PLAUSIBLE_LOAD_MILES,
    )

    fun serviceWindow(
        service: ServiceMoment,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): ServiceWindow = ServiceWindow(
        serviceAtMillis = service.atMillis,
        serviceDay = service.dayIso,
        serviceDayEndMillis = service.dayEndMillis,
        today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate().format(iso),
        nowMillis = nowMillis,
    )

    fun snapshot(baseOdometer: Long, targetInterval: Long, counted: ServiceMiles): MileageSnapshot {
        val totalDrivenMiles = counted.miles.coerceAtLeast(0L)
        val safeBase = baseOdometer.coerceAtLeast(0L)
        val safeInterval = targetInterval.coerceAtLeast(0L)
        val targetOdometer = safeBase + safeInterval
        val currentOdometer = safeBase + totalDrivenMiles
        val remainingMiles = targetOdometer - currentOdometer
        val isUrgent = safeInterval > 0L && remainingMiles <= 0L
        val progressFraction = if (safeInterval > 0L) {
            (totalDrivenMiles.toDouble() / safeInterval.toDouble()).toFloat().coerceIn(0f, 1f)
        } else {
            0f
        }

        return MileageSnapshot(
            targetOdometer = targetOdometer,
            totalDrivenMiles = totalDrivenMiles,
            currentOdometer = currentOdometer,
            remainingMiles = remainingMiles,
            milesSinceService = totalDrivenMiles,
            loadCount = counted.loadCount,
            isUrgent = isUrgent,
            progressFraction = progressFraction,
        )
    }

    fun progressForTask(
        task: MaintenanceTask,
        loads: List<LoadInput>,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): MaintenanceProgress {
        val counted = if (task.reminderType == MaintenanceReminderType.MILES) {
            val snap = calculate(0L, 0L, serviceMoment(task, zoneId), loads, nowMillis, zoneId)
            ServiceMiles(snap.milesSinceService, snap.loadCount)
        } else {
            ServiceMiles(0L, 0)
        }
        return progressForTask(task, counted, Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate())
    }

    /**
     * Same result as the list overload when [counted] is the SQL sum over
     * [serviceWindow] for this task. DATE tasks ignore [counted].
     */
    @Suppress("MaxLineLength")
    fun progressForTask(task: MaintenanceTask, counted: ServiceMiles, today: LocalDate = LocalDate.now()): MaintenanceProgress =
        when (task.reminderType) {
            MaintenanceReminderType.MILES -> {
                val base = (task.odometerAtStart ?: 0.0).roundToLong().coerceAtLeast(0L)
                val interval = (task.intervalMiles ?: 0.0).roundToLong().coerceAtLeast(0L)
                val snap = snapshot(base, interval, counted)
                MaintenanceProgress(
                    task = task,
                    milesDrivenSinceStart = snap.milesSinceService.toDouble(),
                    estimatedOdometer = snap.currentOdometer.toDouble(),
                    targetOdometer = snap.targetOdometer.toDouble(),
                    milesRemaining = snap.remainingMiles.coerceAtLeast(0L).toDouble(),
                    daysRemaining = null,
                    isDue = snap.isUrgent,
                    loadsCounted = snap.loadCount,
                    progressFraction = snap.progressFraction,
                )
            }

            MaintenanceReminderType.DATE -> {
                val due = task.dueDate?.let { runCatching { LocalDate.parse(it.take(10), iso) }.getOrNull() }
                val daysLeft = due?.let { ChronoUnit.DAYS.between(today, it) }
                val isDue = due != null && !today.isBefore(due)
                MaintenanceProgress(
                    task = task,
                    milesDrivenSinceStart = 0.0,
                    estimatedOdometer = task.odometerAtStart,
                    targetOdometer = null,
                    milesRemaining = null,
                    daysRemaining = daysLeft,
                    isDue = isDue,
                    loadsCounted = 0,
                    progressFraction = 0f,
                )
            }
        }
}
