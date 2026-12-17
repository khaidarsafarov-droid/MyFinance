package com.truckerload.presentation.screens.add

import com.truckerload.domain.model.Load

/**
 * Update a load that already uses this Trip ID.
 * Finish date, dispute fields, and penalties stay on the saved row.
 * Stops come from the new draft but point at the saved row id.
 */
internal fun mergeExistingTripLoad(existing: Load, incoming: Load): Load = incoming.copy(
    id = existing.id,
    parsedAt = existing.parsedAt,
    actualFinishDate = existing.actualFinishDate,
    isDispute = existing.isDispute,
    disputeResponseDate = existing.disputeResponseDate,
    disputeCompleted = existing.disputeCompleted,
    disputeAmount = existing.disputeAmount,
    disputeApplyToLoad = existing.disputeApplyToLoad,
    disputeAmountApplied = existing.disputeAmountApplied,
    penalties = existing.penalties,
    broker = incoming.broker?.takeIf { it.isNotBlank() } ?: existing.broker,
    pickupWindow = incoming.pickupWindow?.takeIf { it.isNotBlank() } ?: existing.pickupWindow,
    deliveryWindow = incoming.deliveryWindow?.takeIf { it.isNotBlank() } ?: existing.deliveryWindow,
    equipmentType = incoming.equipmentType ?: existing.equipmentType,
    deadheadMiles = if (incoming.deadheadMiles > 0.0) incoming.deadheadMiles else existing.deadheadMiles,
    pickupDate = incoming.pickupDate ?: existing.pickupDate,
    stops = incoming.stops.map { stop -> stop.copy(loadId = existing.id) },
)
