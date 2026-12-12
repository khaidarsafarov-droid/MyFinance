package com.truckerload.domain.parser

import com.truckerload.domain.model.Load
import com.truckerload.domain.money.Money
import com.truckerload.utils.dateStringToStartOfDayMillis
import com.truckerload.utils.getFirstPickUpMillis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

/** Pickup alarms start from the stored pickup date; document imports keep the date printed on them. */
class LoadPickupDateTest {
    private val today = LocalDate.of(2026, 12, 11)
    private val now = 1_765_000_000_000L

    private fun load(date: String, pickupDate: String?) = Load(
        id = "L1",
        tripId = "T-1",
        date = date,
        totalRate = Money.fromDollars(1500.0),
        totalMiles = 800.0,
        pointA = "Dallas, TX",
        pointB = "Atlanta, GA",
        puCount = 1,
        delCount = 1,
        weekNumber = 0,
        year = 0,
        rawMessage = "",
        parsedAt = 0L,
        updatedAt = 0L,
        pickupDate = pickupDate,
    )

    @Test
    fun readsTheFirstStopsPickupDate() {
        val text = "RATE CONFIRMATION\nPickup: Acme Foods, Dallas TX\n12/14/2026 08:00\nDelivery: Atlanta GA\n12/16/2026"
        assertEquals("2026-12-14", LoadPickupDate.fromDocument(text, now, today))
    }

    @Test
    fun documentWithoutPickupDateIsNull() {
        assertNull(LoadPickupDate.fromDocument("Invoice 123\nTotal $1,500.00", now, today))
    }

    @Test
    fun alarmDayPrefersPickupDateAndFallsBackToLoadDate() {
        assertEquals("2026-12-14", LoadPickupDate.alarmDay(load("2026-12-16", "2026-12-14")))
        assertEquals("2026-12-16", LoadPickupDate.alarmDay(load("2026-12-16", null)))
        assertEquals("2026-12-16", LoadPickupDate.alarmDay(load("2026-12-16", "tomorrow")))
        assertEquals("2026-12-16", LoadPickupDate.alarmDay(load("2026-12-16", "2026-02-30")))
    }

    @Test
    fun firstPickupWithoutStopsUsesPickupDate() {
        assertEquals(
            dateStringToStartOfDayMillis("2026-12-14"),
            getFirstPickUpMillis(load("2026-12-16", "2026-12-14")),
        )
        assertEquals(
            dateStringToStartOfDayMillis("2026-12-16"),
            getFirstPickUpMillis(load("2026-12-16", null)),
        )
    }
}
