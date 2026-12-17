package com.truckerload.data.premium

import com.android.billingclient.api.Purchase

/**
 * Which Play purchase states open Premium.
 *
 * A PURCHASED subscription (a Play free trial included) is entitled right away, even while
 * acknowledgePurchase has not gone through yet: Google allows three days to acknowledge, so a
 * network drop must not lock out a driver who already paid. PENDING never unlocks.
 */
internal object PlayPurchaseEntitlement {
    /** Back-off for re-trying a failed acknowledge while the app is running. */
    val ACK_RETRY_DELAYS_MS: List<Long> = listOf(30_000L, 120_000L, 600_000L, 1_800_000L)

    fun isActive(purchaseStates: List<Int>): Boolean =
        purchaseStates.any { it == Purchase.PurchaseState.PURCHASED }
}
