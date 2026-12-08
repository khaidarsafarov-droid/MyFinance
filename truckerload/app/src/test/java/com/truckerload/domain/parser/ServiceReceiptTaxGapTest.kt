package com.truckerload.domain.parser

import org.junit.Assert.assertEquals
import org.junit.Test

class ServiceReceiptTaxGapTest {

    @Test
    fun addsTaxLine_whenLinesSumToLessThanTheTotal() {
        val parsed = ServiceReceiptTextParser.parse(
            """
            Love's Truck Care
            Oil change 80.00
            Filter 20.00
            Sales tax 8.50
            TOTAL 108.50
            """.trimIndent(),
        )
        val descriptions = parsed.lineItems.map { it.description }
        assertEquals(true, descriptions.any { it == ServiceReceiptTextParser.TAX_LINE })
        val sum = parsed.lineItems.sumOf { it.amount }
        assertEquals(108.50, sum, 0.02)
    }
}
