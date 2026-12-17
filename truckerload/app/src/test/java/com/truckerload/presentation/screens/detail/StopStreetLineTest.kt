package com.truckerload.presentation.screens.detail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StopStreetLineTest {
    @Test
    fun cutsCityStateZipSuffix() {
        assertEquals("100 Logistics Dr", stopStreetLine("100 Logistics Dr, Garner, NC 27529", "Garner, NC 27529"))
    }

    @Test
    fun cutsCityStateSuffixWhenZipOnlyInCityLine() {
        assertEquals("100 Logistics Dr", stopStreetLine("100 Logistics Dr, Garner, NC", "Garner, NC 27529"))
    }

    @Test
    fun keepsAddressWithoutCitySuffix() {
        assertEquals("SWF2, Garner, NC", stopStreetLine("SWF2, Garner, NC", "Raleigh, NC 27601"))
    }

    @Test
    fun nullWhenAddressIsTheCityLine() {
        assertNull(stopStreetLine("Dallas, TX", "Dallas, TX 75201"))
        assertNull(stopStreetLine("", "Dallas, TX"))
    }
}
