package com.truckerload.presentation.screens.edit

import com.truckerload.domain.model.ActualFinishDate
import com.truckerload.domain.model.DeadheadMiles
import com.truckerload.domain.model.DisputePayout
import com.truckerload.domain.model.EquipmentType
import com.truckerload.domain.model.Load
import com.truckerload.domain.model.Penalty
import com.truckerload.domain.model.Stop
import com.truckerload.domain.model.StopType
import com.truckerload.domain.model.lastDelDateTimeFromStops
import com.truckerload.domain.model.normalizeTripId
import com.truckerload.domain.model.withRouteMetrics
import com.truckerload.domain.money.Money
import com.truckerload.domain.money.MoneyInput
import com.truckerload.domain.parser.DecimalInput
import com.truckerload.domain.units.MeasurementUnits
import com.truckerload.presentation.screens.add.BookingText
import com.truckerload.presentation.screens.add.withStopTypes
import com.truckerload.utils.withReportingWeek
import java.time.Instant
import java.time.ZoneId

/** Fields the edit screen shows. Everything else on [Load] is left untouched. */
data class EditLoadFormState(
    val tripId: String,
    val loadDate: String,
    val finishDate: String,
    val totalRate: String,
    val totalMiles: String,
    val pointA: String,
    val pointB: String,
    val equipmentType: EquipmentType?,
    val disputeLoad: Load,
    /** Empty miles to the pickup in the display unit (GB-137 area 1 #11). Blank means none. */
    val deadhead: String = "",
    /** Broker and appointment times (GB-137 area 1 #12). */
    val booking: BookingText = BookingText(),
    /** Edited stop list (middle stops and PU / DEL); null keeps the stored stops. */
    val stops: List<Stop>? = null,
    /** Penalties as edited; null keeps the stored list (GB-137 area 2 #8). */
    val penalties: List<Penalty>? = null,
)

/**
 * Maps a stored load onto the edit form and back.
 * Opening the form and saving it without edits returns the same [Load].
 */
object EditLoadForm {
    fun moneyText(amount: Money): String = amount.formatPlain()

    /** Ignores a process-death draft that still holds `Money(cents=…)`. */
    fun rateField(saved: String?, amount: Money): String {
        if (saved.isNullOrBlank() || saved.startsWith("Money(")) return moneyText(amount)
        return saved
    }

    fun milesText(miles: Double, metric: Boolean): String {
        if (!miles.isFinite()) return ""
        val display = MeasurementUnits.displayDistance(miles, metric)
        return if (metric) MeasurementUnits.formatInput(display) else plainMiles(display)
    }

    /** Blank when the load has no empty miles, so the field shows its label. */
    fun deadheadText(miles: Double, metric: Boolean): String = if (miles > 0.0) milesText(miles, metric) else ""

    /** Untouched booking text keeps the stored values exactly. */
    private fun withBooking(original: Load, booking: BookingText): Load =
        if (booking == BookingText.of(original)) original else booking.applyTo(original)

    private fun withStops(next: Load, stops: List<Stop>?): Load {
        if (stops == null || stops == next.stops) return next
        return next.copy(stops = stops).withStopTypes(stops.map { it.type })
    }

    private fun fieldsOk(original: Load, form: EditLoadFormState, metric: Boolean): Boolean {
        val distanceOk = milesOk(original, form.totalMiles, metric) && deadheadOk(original, form.deadhead, metric)
        return rateOk(original, form.totalRate) && distanceOk
    }

    private fun deadheadOk(original: Load, text: String, metric: Boolean): Boolean {
        if (text.isBlank() || text == deadheadText(original.deadheadMiles, metric)) return true
        return (DecimalInput.parse(text) ?: -1.0) >= 0.0
    }

    private fun resolveDeadhead(original: Load, text: String, metric: Boolean): Double {
        if (text == deadheadText(original.deadheadMiles, metric)) return original.deadheadMiles
        val parsed = if (text.isBlank()) 0.0 else DecimalInput.parse(text)
        val stored = parsed?.let { MeasurementUnits.storedDistance(it, metric) } ?: original.deadheadMiles
        return DeadheadMiles.normalize(stored)
    }

    fun finishText(load: Load, focusFinish: Boolean, nowMillis: Long): String {
        ActualFinishDate.normalize(load.actualFinishDate)?.let { return it }
        val fromStops = load.lastDelDateTimeFromStops().orEmpty()
        if (focusFinish && fromStops.length == 10) {
            return ActualFinishDate.combineNow(fromStops, nowMillis)
        }
        if (focusFinish && fromStops.isBlank()) {
            val today = Instant.ofEpochMilli(nowMillis)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
                .toString()
            return ActualFinishDate.combineNow(today, nowMillis)
        }
        return fromStops
    }

    fun fromLoad(
        load: Load,
        metric: Boolean = false,
        focusFinish: Boolean = false,
        nowMillis: Long = 0L,
    ): EditLoadFormState = EditLoadFormState(
        tripId = load.tripId,
        loadDate = load.date,
        finishDate = finishText(load, focusFinish, nowMillis),
        totalRate = moneyText(load.totalRate),
        totalMiles = milesText(load.totalMiles, metric),
        pointA = load.pointA,
        pointB = load.pointB,
        equipmentType = load.equipmentType,
        disputeLoad = load,
        deadhead = deadheadText(load.deadheadMiles, metric),
        booking = BookingText.of(load),
        penalties = load.penalties,
    )

    /** Save error for a form that [apply] refused: a broken date, otherwise a bad number. */
    fun invalidMessageRes(loadDate: String): Int = if (loadDateOk(loadDate)) {
        com.truckerload.R.string.edit_load_invalid_number
    } else {
        com.truckerload.R.string.edit_load_date_invalid
    }

    /** GB-137 area 1 #6: blank keeps the stored date; anything else must be a real ISO day (YYYY-MM-DD). */
    fun loadDateOk(text: String): Boolean {
        val trimmed = text.trim()
        return trimmed.isEmpty() || runCatching { java.time.LocalDate.parse(trimmed) }.isSuccess
    }

    /**
     * @return null when the rate or miles text cannot be saved.
     * Unedited money, miles, dates, points, dispute, notes, and derived metrics stay as stored.
     */
    fun apply(
        original: Load,
        form: EditLoadFormState,
        metric: Boolean = false,
        nowMillis: Long,
        focusFinish: Boolean = false,
    ): Load? {
        if (!fieldsOk(original, form, metric)) return null
        if (!loadDateOk(form.loadDate)) return null
        val dispute = form.disputeLoad
        var next = withPenalties(withBooking(original, form.booking), form.penalties).copy(
            tripId = if (form.tripId.isBlank() || form.tripId == original.tripId) {
                original.tripId
            } else {
                normalizeTripId(form.tripId)
            },
            date = form.loadDate.trim().ifBlank { original.date },
            totalRate = resolveRate(original, form.totalRate),
            totalMiles = resolveMiles(original, form.totalMiles, metric),
            deadheadMiles = resolveDeadhead(original, form.deadhead, metric),
            pointA = form.pointA,
            pointB = form.pointB,
            equipmentType = form.equipmentType,
            actualFinishDate = resolveFinish(original, form.finishDate, focusFinish),
            isDispute = dispute.isDispute,
            disputeResponseDate = dispute.disputeResponseDate,
            disputeCompleted = dispute.disputeCompleted,
            disputeAmount = dispute.disputeAmount,
            disputeApplyToLoad = dispute.disputeApplyToLoad,
            disputeAmountApplied = dispute.disputeAmountApplied,
        )
        next = withStops(DisputePayout.settleFrom(original, next), form.stops)
        val scheduleChanged = next.actualFinishDate != original.actualFinishDate ||
            next.date != original.date ||
            next.stops != original.stops
        val rateChanged = next.totalRate != original.totalRate
        val pointsChanged = next.pointA != original.pointA || next.pointB != original.pointB
        if (next.stops != original.stops) {
            val metrics = next.withRouteMetrics()
            next = metrics.copy(pointA = next.pointA, pointB = next.pointB)
        } else if (scheduleChanged || rateChanged) {
            val duration = if (scheduleChanged) next.withRouteMetrics().durationDays else next.durationDays
            next = next.copy(durationDays = duration, pace = paceFor(next.totalRate, duration))
        }
        if (pointsChanged) {
            val route = if (next.pointA.isNotBlank() && next.pointB.isNotBlank()) {
                "${next.pointA} → ${next.pointB}"
            } else {
                ""
            }
            next = next.copy(
                route = route,
                firstPuCityState = next.pointA,
                lastDelCityState = next.pointB,
                stops = stopsWithUpdatedEndpoints(next.stops, next.pointA, next.pointB),
            )
        }
        if (next.date != original.date || next.actualFinishDate != original.actualFinishDate) {
            val weeked = next.withReportingWeek()
            next = next.copy(weekNumber = weeked.weekNumber, year = weeked.year)
        }
        if (next == original) return original
        return next.copy(updatedAt = nowMillis)
    }

    private fun withPenalties(original: Load, penalties: List<Penalty>?): Load =
        if (penalties == null || penalties == original.penalties) original else original.copy(penalties = penalties)

    private fun rateOk(original: Load, text: String): Boolean {
        if (text == moneyText(original.totalRate)) return true
        return MoneyInput.parse(text)?.isPositive() == true
    }

    private fun milesOk(original: Load, text: String, metric: Boolean): Boolean {
        if (text == milesText(original.totalMiles, metric)) return true
        val parsed = DecimalInput.parse(text) ?: return false
        return parsed >= 0.0
    }

    private fun resolveRate(original: Load, text: String): Money {
        if (text == moneyText(original.totalRate)) return original.totalRate
        return MoneyInput.parse(text) ?: original.totalRate
    }

    private fun resolveMiles(original: Load, text: String, metric: Boolean): Double {
        if (text == milesText(original.totalMiles, metric)) return original.totalMiles
        val parsed = DecimalInput.parse(text) ?: return original.totalMiles
        val stored = MeasurementUnits.storedDistance(parsed, metric)
        return if (stored == original.totalMiles) original.totalMiles else stored
    }

    private fun resolveFinish(original: Load, text: String, focusFinish: Boolean): String? {
        val baseline = finishText(original, focusFinish = false, nowMillis = 0L)
        // The Finish chip prefills the stop time. That text matches the "untouched"
        // baseline, but the driver just asked to save it as the actual finish.
        if (!focusFinish && text == baseline) return original.actualFinishDate
        return ActualFinishDate.normalize(text)
    }

    /** Same pace rule as [com.truckerload.domain.model.withRouteMetrics], using the stored duration. */
    private fun paceFor(rate: Money, durationDays: Double): Money {
        if (durationDays <= 0.0) return Money.ZERO
        val days = kotlin.math.ceil(durationDays).toInt().coerceAtLeast(1)
        return rate.dividedBy(days)
    }

    private fun plainMiles(miles: Double): String {
        val raw = miles.toString()
        if (raw.contains('E', ignoreCase = true)) return MeasurementUnits.formatInput(miles)
        return if (raw.endsWith(".0")) raw.dropLast(2) else raw
    }

    /** Keep first PU / last DEL in sync so [withRouteMetrics] cannot revert edited points. */
    private fun stopsWithUpdatedEndpoints(stops: List<Stop>, pointA: String, pointB: String): List<Stop> {
        if (stops.isEmpty()) return stops
        val firstPu = stops.indexOfFirst { it.type == StopType.PU }
        val lastDel = stops.indexOfLast { it.type == StopType.DEL }
        return stops.mapIndexed { index, stop ->
            when (index) {
                firstPu -> stopAtPoint(stop, pointA)
                lastDel -> stopAtPoint(stop, pointB)
                else -> stop
            }
        }
    }

    private fun stopAtPoint(stop: Stop, point: String): Stop {
        val (city, state) = splitCityState(point)
        return stop.copy(
            city = city,
            state = state,
            fullAddress = point.ifBlank { stop.fullAddress },
        )
    }

    private fun splitCityState(point: String): Pair<String, String> {
        val trimmed = point.trim()
        val comma = trimmed.lastIndexOf(',')
        if (comma <= 0) return trimmed to ""
        return trimmed.substring(0, comma).trim() to trimmed.substring(comma + 1).trim()
    }
}
