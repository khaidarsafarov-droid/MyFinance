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

    private fun assertCanadian(line: String, city: String, province: String, postal: String) {
        val parts = ParseUtils.parseAddressLine(line)
        assertEquals(line, city, parts.city)
        assertEquals(line, province, parts.state)
        assertEquals(line, postal, parts.zip)
    }

    @Test
    fun canadianPostalCodeFormatsFromRatecons() {
        assertCanadian("Brampton, ON L6T-5M3", "Brampton", "ON", "L6T 5M3")
        assertCanadian("Toronto, ON  M5H  2N2", "Toronto", "ON", "M5H 2N2")
        assertCanadian("Toronto, ON, M5H 2N2", "Toronto", "ON", "M5H 2N2")
        assertCanadian("Toronto, ON M5H 2N2, Canada", "Toronto", "ON", "M5H 2N2")
        assertCanadian("Toronto, ON M5H 2N2, CA", "Toronto", "ON", "M5H 2N2")
        assertCanadian("Toronto, ON M5H2N2", "Toronto", "ON", "M5H 2N2")
        assertCanadian("toronto, on m5h 2n2", "toronto", "ON", "M5H 2N2")
        assertCanadian("Montréal, QC H3B 4W8", "Montréal", "QC", "H3B 4W8")
    }

    @Test
    fun usZipPlusFourAndCaliforniaAreUnchanged() {
        val zip4 = ParseUtils.parseAddressLine("Garner, NC 27529-1234")
        assertEquals("NC", zip4.state)
        assertEquals("27529-1234", zip4.zip)
        val ca = ParseUtils.parseAddressLine("Fontana, CA 92335")
        assertEquals("Fontana", ca.city)
        assertEquals("CA", ca.state)
        assertEquals("92335", ca.zip)
    }

    @Test
    fun canadianPostalCodeWithEnOrEmDashAndOnlyRealProvinces() {
        assertCanadian("Brampton, ON L6T\u20135M3", "Brampton", "ON", "L6T 5M3")
        assertCanadian("Brampton, ON L6T \u2014 5M3", "Brampton", "ON", "L6T 5M3")
        val notProvince = ParseUtils.parseAddressLine("Springfield, ZZ L6T 5M3")
        org.junit.Assert.assertNotEquals("ZZ", notProvince.state)
        val ca = ParseUtils.parseAddressLine("Toronto, ON M5H 2N2, CA")
        assertEquals("ON", ca.state)
    }
}
