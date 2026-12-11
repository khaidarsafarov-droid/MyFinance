package com.truckerload.domain.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MoneyScanSignTest {

    private fun values(text: String): List<Double> = MoneyScan.amounts(text).map { it.value }

    @Test
    fun negativesStayNegativeAndLabeledRatesStay() {
        assertEquals(listOf(-450.0), values("Fuel Advance: -$450.00"))
        assertEquals(listOf(-469.99), values("refund ($469.99)"))
        assertEquals(listOf(-50.0), values("Total: $50.00-"))
        assertEquals(listOf(-150.0), values("Net: -150.00"))
        assertEquals(listOf(2000.0), values("Rate: 2000"))
        assertEquals(listOf(2500.0), values("03/15/2026  Total: 2,500.00"))
        assertEquals(listOf(2200.0), values("Boise, ID  Rate: 2,200.00"))
        assertTrue(values("Total: 42000 lbs").isEmpty())
    }

    @Test
    fun decemberInJanuaryIsLastYear() {
        val today = LocalDate.of(2026, 1, 2)
        assertEquals(LocalDate.of(2025, 12, 30), MultilingualDate.extract("pickup Dec 30", today))
    }

    @Test
    fun uncertainFieldsKeepTheDecisionInReviewAndNanIsRejected() {
        val review = ParseConfidence.assess(0.97, hasParsedValue = true, uncertainFields = listOf("gallons"))
        assertEquals(ReviewDecision.NEEDS_REVIEW, review.decision)
        assertEquals(listOf("gallons"), review.uncertainFields)
        val nan = ParseConfidence.assess(Double.NaN, hasParsedValue = true, uncertainFields = listOf("total"))
        assertEquals(ReviewDecision.REJECT, nan.decision)
        assertEquals(0.0, nan.confidence, 0.0)
    }
}
