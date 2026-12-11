package com.truckerload.domain.parser

import org.junit.Assert.assertEquals
import org.junit.Test

class ParseAddressLineTest {

    @Test
    fun canadianPostalCodeStaysWithTheProvince() {
        val parts = ParseUtils.parseAddressLine("Toronto, ON M5H 2N2")
        assertEquals("Toronto", parts.city)
        assertEquals("ON", parts.state)
        assertEquals("M5H 2N2", parts.zip)
    }

    @Test
    fun usCityStateZipIsUnchanged() {
        val parts = ParseUtils.parseAddressLine("Garner, NC 27529")
        assertEquals("Garner", parts.city)
        assertEquals("NC", parts.state)
        assertEquals("27529", parts.zip)
    }
}
