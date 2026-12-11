package com.truckerload.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class StopTimezoneTest {
    @Test
    fun sameClockTimeIsOneHourEarlierInChicagoThanNewYork() {
        val eastern = stopMillisForLoad("2026-06-10 08:00", "2026-06-10", "America/New_York")
        val central = stopMillisForLoad("2026-06-10 08:00", "2026-06-10", "America/Chicago")
        assertEquals(60L * 60L * 1000L, central!! - eastern!!)
    }
}
