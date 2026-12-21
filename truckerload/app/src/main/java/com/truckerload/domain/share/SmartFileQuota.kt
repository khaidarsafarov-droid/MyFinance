@file:Suppress("MaxLineLength")

package com.truckerload.domain.share

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Free drivers get [FREE_PER_MONTH] smart auto-fills per calendar month.
 * Preview and Back never consume quota. Premium is unlimited.
 */
object SmartFileQuota {
    const val FREE_PER_MONTH = 3
    const val PENDING_TTL_MS = 24L * 60L * 60L * 1000L

    private val MONTH = DateTimeFormatter.ofPattern("yyyy-MM")

    fun monthKey(nowMs: Long, zone: java.time.ZoneId = ZoneOffset.UTC): String = Instant.ofEpochMilli(nowMs).atZone(zone).format(MONTH)

    fun remaining(used: Int, premium: Boolean): Int {
        if (premium) return Int.MAX_VALUE
        return (FREE_PER_MONTH - used.coerceAtLeast(0)).coerceAtLeast(0)
    }

    fun canAutoFill(used: Int, premium: Boolean): Boolean = premium || remaining(used, premium = false) > 0

    fun pendingAlive(savedAtMs: Long, nowMs: Long): Boolean {
        if (savedAtMs <= 0L) return false
        val age = nowMs - savedAtMs
        return age in 0..PENDING_TTL_MS
    }
}

interface SmartFileQuotaStore {
    fun used(monthKey: String): Int
    fun increment(monthKey: String): Int
}

class MemorySmartFileQuotaStore : SmartFileQuotaStore {
    private val usedByMonth = mutableMapOf<String, Int>()

    override fun used(monthKey: String): Int = usedByMonth[monthKey] ?: 0

    override fun increment(monthKey: String): Int {
        val next = used(monthKey) + 1
        usedByMonth[monthKey] = next
        return next
    }
}
