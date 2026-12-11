package com.truckerload.domain.paycheck

import com.truckerload.domain.model.Paycheck
import com.truckerload.domain.money.Money
import com.truckerload.domain.money.sum

/** Hero card numbers for a period. Gross / deductions / $/mi are null when no row has them. */
data class PaycheckSummary(
    val count: Int,
    val net: Money,
    val gross: Money?,
    val deductions: Money?,
    val miles: Double,
    val netPerMile: Double?,
) {
    companion object {
        val EMPTY = PaycheckSummary(0, Money.ZERO, null, null, 0.0, null)

        fun of(entries: List<Paycheck>): PaycheckSummary {
            if (entries.isEmpty()) return EMPTY
            val grosses = entries.mapNotNull { it.grossAmount }
            val deductions = entries.mapNotNull { it.deductions }
            val withMiles = entries.filter { (it.miles ?: 0.0) > 0.0 }
            val miles = withMiles.sumOf { it.miles ?: 0.0 }
            return PaycheckSummary(
                count = entries.size,
                net = entries.map { it.netAmount }.sum(),
                gross = grosses.takeIf { it.isNotEmpty() }?.sum(),
                deductions = deductions.takeIf { it.isNotEmpty() }?.sum(),
                miles = miles,
                netPerMile = PaycheckMath.netPerMile(withMiles.map { it.netAmount }.sum(), miles),
            )
        }
    }
}

object PaycheckMath {
    /** Net $/mile; null without miles. */
    fun netPerMile(net: Money, miles: Double?): Double? {
        val m = miles ?: return null
        if (m <= 0.0) return null
        return net.cents / CENTS_PER_DOLLAR / m
    }

    fun netPerMile(paycheck: Paycheck): Double? = netPerMile(paycheck.netAmount, paycheck.miles)

    private const val CENTS_PER_DOLLAR = 100.0
}
