package com.truckerload.presentation.screens.detail

import com.truckerload.domain.model.Load
import com.truckerload.domain.model.Stop
import com.truckerload.domain.model.StopType
import com.truckerload.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class LoadDetailScheduledPickupTest {

    @Test
    fun sameClockTimeInEtAndCtDiffersByOneHour() {
        val et = scheduledPickupMillis(loadAt("2026-07-06 14:00", "ET"))
        val ct = scheduledPickupMillis(loadAt("2026-07-06 14:00", "CT"))
        assertNotNull(et)
        assertNotNull(ct)
        assertEquals(ONE_HOUR_MS, ct!! - et!!)
        assertEquals(et, scheduledPickupMillis(loadAt("2026-07-06 14:00", "America/New_York")))
        assertEquals(ct, scheduledPickupMillis(loadAt("2026-07-06 14:00", "America/Chicago")))
    }

    private fun loadAt(scheduledTime: String, timezone: String) = Load(
        id = "l1",
        tripId = "T1",
        date = "2026-07-06",
        totalRate = Money.ZERO,
        totalMiles = 0.0,
        pointA = "A",
        pointB = "B",
        puCount = 1,
        delCount = 0,
        weekNumber = 1,
        year = 2026,
        rawMessage = "",
        parsedAt = 0L,
        updatedAt = 0L,
        stops = listOf(
            Stop(
                id = 1,
                loadId = "l1",
                stopNumber = 1,
                type = StopType.PU,
                puNumber = null,
                note = null,
                scheduledTime = scheduledTime,
                timezone = timezone,
                facilityCode = null,
                fullAddress = "",
                city = "",
                state = "",
                zip = "",
            ),
        ),
    )

    private companion object {
        const val ONE_HOUR_MS = 3_600_000L
    }
}
