package com.truckerload.domain.share

import org.junit.Assert.assertEquals
import org.junit.Test

/** Same cases as the iOS `InboundFuelLocation` tests, plus the no-double-prefix guard. */
class ShareFuelLocationTest {

    @Test
    fun defPrefixesLocationAndVendor() {
        assertEquals("DEF", ShareFuelLocation.text(marksDef = true, location = null, vendor = null))
        assertEquals(
            "DEF · Pilot · Love's",
            ShareFuelLocation.text(marksDef = true, location = "Pilot", vendor = "Love's"),
        )
        assertEquals("Pilot", ShareFuelLocation.text(marksDef = false, location = "Pilot", vendor = null))
    }

    @Test
    fun vendorAlreadyInsideTheLocationIsNotRepeated() {
        assertEquals(
            "DEF · Love's, Pilot",
            ShareFuelLocation.text(marksDef = true, location = "Love's, Pilot", vendor = "Love's"),
        )
    }

    @Test
    fun aLocationThatAlreadyStartsWithDefIsLeftAlone() {
        assertEquals(
            "DEF · Pilot",
            ShareFuelLocation.text(marksDef = true, location = "DEF · Pilot", vendor = null),
        )
    }
}
