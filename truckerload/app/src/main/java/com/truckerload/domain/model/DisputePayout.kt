package com.truckerload.domain.model

import com.truckerload.domain.money.Money

/**
 * When a dispute is marked completed, optionally add the claimed amount to the load rate.
 * [Load.disputeAmountApplied] prevents adding twice on later saves.
 * Un-completing subtracts that amount so [Load.totalRate] does not stay inflated.
 */
object DisputePayout {

    /**
     * Merge a UI snapshot onto the latest persisted load so a stale in-flight
     * save cannot un-complete a dispute or roll [Load.totalRate] backwards.
     * A newer snapshot that clears [Load.disputeCompleted] is the driver turning
     * the dispute back off and must reach [settleFrom].
     */
    fun mergeIncoming(previous: Load, incoming: Load): Load {
        if (previous.disputeCompleted && !incoming.disputeCompleted) {
            if (incoming.updatedAt > previous.updatedAt) {
                return incoming.copy(totalRate = previous.totalRate)
            }
            return previous.copy(
                disputeAmount = incoming.disputeAmount ?: previous.disputeAmount,
            )
        }
        if (previous.disputeCompleted) {
            val newer = incoming.updatedAt > previous.updatedAt
            return previous.copy(
                disputeAmount = incoming.disputeAmount ?: previous.disputeAmount,
                disputeApplyToLoad = if (newer) incoming.disputeApplyToLoad else previous.disputeApplyToLoad,
            )
        }
        return incoming.copy(totalRate = previous.totalRate)
    }

    fun settleFrom(previous: Load, next: Load): Load {
        if (!next.disputeCompleted) {
            if (previous.disputeAmountApplied) {
                val amount = previous.disputeAmount ?: next.disputeAmount ?: Money.ZERO
                val reversed = if (amount.isPositive()) {
                    (previous.totalRate - amount).coerceAtLeast(Money.ZERO)
                } else {
                    next.totalRate
                }
                return next.copy(
                    totalRate = reversed,
                    disputeAmountApplied = false,
                )
            }
            return next.copy(disputeAmountApplied = false)
        }
        if (previous.disputeAmountApplied) return resettleApplied(previous, next)
        val amount = next.disputeAmount ?: Money.ZERO
        if (!next.disputeApplyToLoad || !amount.isPositive()) {
            return next.copy(disputeAmountApplied = false)
        }
        return next.copy(
            totalRate = next.totalRate + amount,
            disputeAmountApplied = true,
        )
    }

    /**
     * GB-137 area 2 #1: the dispute amount was already added to the rate. If the amount changed or
     * "Add to load" was turned off, take the old amount back out first, then add the new one if wanted.
     */
    private fun resettleApplied(previous: Load, next: Load): Load {
        val prevAmount = previous.disputeAmount ?: Money.ZERO
        val nextAmount = next.disputeAmount ?: Money.ZERO
        if (next.disputeApplyToLoad && nextAmount == prevAmount) {
            return next.copy(disputeAmountApplied = true)
        }
        val base = (next.totalRate - prevAmount).coerceAtLeast(Money.ZERO)
        return if (next.disputeApplyToLoad && nextAmount.isPositive()) {
            next.copy(totalRate = base + nextAmount, disputeAmountApplied = true)
        } else {
            next.copy(totalRate = base, disputeAmountApplied = false)
        }
    }
}
