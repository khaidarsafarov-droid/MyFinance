package com.truckerload.presentation.components

import com.truckerload.domain.model.Stop
import com.truckerload.domain.model.StopType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StopActionsTest {
    private fun stop(address: String = "", city: String = "", state: String = "", zip: String = "", pu: String? = null) =
        Stop(1, "L", 2, StopType.DEL, pu, null, "", "", "WH-9", address, city, state, zip)

    @Test
    fun navigationPrefersFullAddress() {
        val full = "1 Main St, Reno, NV 89501"
        assertEquals(full, stopNavigationQuery(stop(full, "Reno", "NV", "89501")))
    }

    @Test
    fun navigationFallsBackToCityStateZip() {
        assertEquals("Reno, NV 89501", stopNavigationQuery(stop(city = "Reno", state = "NV", zip = "89501")))
    }

    @Test
    fun navigationNullWhenNothingKnown() {
        assertNull(stopNavigationQuery(stop()))
    }

    @Test
    fun copyTextIncludesHeaderCodeFacilityAddress() {
        assertEquals("DEL #2\nAPPT 4411\nWH-9\nReno, NV", stopCopyText(stop(city = "Reno", state = "NV", pu = "APPT 4411")))
    }
}
