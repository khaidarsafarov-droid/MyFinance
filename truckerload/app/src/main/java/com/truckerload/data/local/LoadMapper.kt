package com.truckerload.data.local

import com.truckerload.data.local.entities.LoadEntity
import com.truckerload.data.local.entities.PenaltyEntity
import com.truckerload.data.local.entities.StopEntity
import com.truckerload.domain.money.Money
import com.truckerload.domain.model.Load
import com.truckerload.domain.model.Penalty
import com.truckerload.domain.model.Stop
import com.truckerload.domain.model.StopType
import com.truckerload.domain.model.withRouteMetrics
import com.truckerload.domain.goal.LoadYieldCalculator
import com.truckerload.domain.parser.ParseUtils
import com.truckerload.utils.getFirstPickUpMillis
import com.truckerload.utils.getLastDeliveryMillis

fun LoadEntity.toDomain(stops: List<StopEntity> = emptyList(), penalties: List<PenaltyEntity> = emptyList()): Load =
    Load(
        id = id,
        tripId = tripId,
        date = date,
        totalRate = Money.fromCents(totalRate),
        totalMiles = ParseUtils.sanitizeLoadedMiles(totalMiles, Money.fromCents(totalRate)),
        deadheadMiles = com.truckerload.domain.model.DeadheadMiles.normalize(deadheadMiles),
        pointA = pointA,
        pointB = pointB,
        puCount = puCount,
        delCount = delCount,
        weekNumber = weekNumber,
        year = year,
        rawMessage = rawMessage,
        parsedAt = parsedAt,
        updatedAt = updatedAt,
        route = route,
        firstPuCityState = firstPuCityState,
        lastDelCityState = lastDelCityState,
        durationDays = durationDays,
        pace = Money.fromCents(pace),
        stopCount = stopCount,
        isDispute = isDispute,
        disputeResponseDate = disputeResponseDate,
        disputeCompleted = disputeCompleted,
        disputeAmount = disputeAmount?.let(Money::fromCents),
        disputeApplyToLoad = disputeApplyToLoad,
        disputeAmountApplied = disputeAmountApplied,
        actualFinishDate = actualFinishDate,
        stops = stops.map { it.toDomain() },
        penalties = penalties.map { it.toDomain() },
        equipmentType = com.truckerload.domain.model.EquipmentType.fromStorage(equipmentType),
        isCancelled = isCancelled,
        cancelledAt = cancelledAt,
        originalRate = originalRate?.let(Money::fromCents),
        originalMiles = originalMiles,
        pickupDate = pickupDate,
        rateConFileName = rateConFileName,
        broker = broker,
        pickupWindow = pickupWindow,
        deliveryWindow = deliveryWindow,
    )

fun Load.toEntity(): LoadEntity {
    val metrics = withRouteMetrics()
    val miles = ParseUtils.sanitizeLoadedMiles(metrics.totalMiles, metrics.totalRate)
    return LoadEntity(
        id = metrics.id,
        tripId = metrics.tripId,
        date = metrics.date,
        totalRate = metrics.totalRate.cents,
        totalMiles = miles,
        deadheadMiles = com.truckerload.domain.model.DeadheadMiles.normalize(metrics.deadheadMiles),
        pointA = metrics.pointA,
        pointB = metrics.pointB,
        puCount = metrics.puCount,
        delCount = metrics.delCount,
        weekNumber = metrics.weekNumber,
        year = metrics.year,
        rawMessage = metrics.rawMessage,
        parsedAt = metrics.parsedAt,
        updatedAt = metrics.updatedAt,
        firstPuMillis = getFirstPickUpMillis(metrics),
        lastDelMillis = LoadYieldCalculator.resolveFinishMillis(metrics)
            ?: getLastDeliveryMillis(metrics),
        route = metrics.route,
        firstPuCityState = metrics.firstPuCityState,
        lastDelCityState = metrics.lastDelCityState,
        durationDays = metrics.durationDays,
        pace = metrics.pace.cents,
        stopCount = metrics.stopCount,
        isDispute = metrics.isDispute,
        disputeResponseDate = metrics.disputeResponseDate,
        disputeCompleted = metrics.disputeCompleted,
        disputeAmount = metrics.disputeAmount?.cents,
        disputeApplyToLoad = metrics.disputeApplyToLoad,
        disputeAmountApplied = metrics.disputeAmountApplied,
        actualFinishDate = metrics.actualFinishDate,
        equipmentType = metrics.equipmentType?.name,
        isCancelled = metrics.isCancelled,
        cancelledAt = metrics.cancelledAt,
        originalRate = metrics.originalRate?.cents,
        originalMiles = metrics.originalMiles,
        pickupDate = metrics.pickupDate,
        rateConFileName = metrics.rateConFileName,
        broker = metrics.broker,
        pickupWindow = metrics.pickupWindow,
        deliveryWindow = metrics.deliveryWindow,
    )
}

fun StopEntity.toDomain(): Stop =
    Stop(
        id = id,
        loadId = loadId,
        stopNumber = stopNumber,
        type = if (type.equals("PU", ignoreCase = true)) StopType.PU else StopType.DEL,
        puNumber = puNumber,
        note = note,
        scheduledTime = scheduledTime,
        timezone = timezone,
        facilityCode = facilityCode,
        fullAddress = fullAddress,
        city = city,
        state = state,
        zip = zip
    )

fun Stop.toEntity(loadId: String): StopEntity =
    StopEntity(
        id = id,
        loadId = loadId,
        stopNumber = stopNumber,
        type = type.name,
        puNumber = puNumber,
        note = note,
        scheduledTime = scheduledTime,
        timezone = timezone,
        facilityCode = facilityCode,
        fullAddress = fullAddress,
        city = city,
        state = state,
        zip = zip
    )

fun PenaltyEntity.toDomain(): Penalty =
    Penalty(id = id, loadId = loadId, description = description, amount = Money.fromCents(amount))

fun Penalty.toEntity(loadId: String): PenaltyEntity =
    PenaltyEntity(id = id, loadId = loadId, description = description, amount = amount.cents)
