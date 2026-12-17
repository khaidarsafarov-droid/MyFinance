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
    private const val SECOND_MS = 1_000L
    private const val MINUTE_MS = 60 * SECOND_MS
    private const val FIRST_RETRY_MS = 30 * SECOND_MS
    private const val SECOND_RETRY_MS = 2 * MINUTE_MS
    private const val THIRD_RETRY_MS = 10 * MINUTE_MS
    private const val LAST_RETRY_MS = 30 * MINUTE_MS

    /** Back-off for re-trying a failed acknowledge while the app is running. */
    val ACK_RETRY_DELAYS_MS: List<Long> = listOf(FIRST_RETRY_MS, SECOND_RETRY_MS, THIRD_RETRY_MS, LAST_RETRY_MS)

    fun isActive(purchaseStates: List<Int>): Boolean =
        purchaseStates.any { it == Purchase.PurchaseState.PURCHASED }
}
