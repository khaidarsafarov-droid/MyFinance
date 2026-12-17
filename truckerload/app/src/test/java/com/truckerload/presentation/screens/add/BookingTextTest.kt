package com.truckerload.presentation.screens.add

import com.truckerload.domain.model.Load
import com.truckerload.domain.money.Money
import com.truckerload.domain.parser.LoadReview
import com.truckerload.domain.parser.TimeWindowText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BookingTextTest {
    private val load = Load(
        id = "l1",
        tripId = "T-1",
        date = "2026-12-01",
        totalRate = Money.fromDollars(1000.0),
        totalMiles = 500.0,
        pointA = "A",
        pointB = "B",
        puCount = 1,
        delCount = 1,
        weekNumber = 49,
        year = 2026,
        rawMessage = "",
        parsedAt = 0L,
        updatedAt = 0L,
    )

    @Test
    fun applyTrimsAndBlankBecomesNull() {
        val saved = BookingText(" TQL ", "08:00-12:00", "  ").applyTo(load)

        assertEquals("TQL", saved.broker)
        assertEquals("08:00-12:00", saved.pickupWindow)
        assertNull(saved.deliveryWindow)
    }

    @Test
    fun roundTripsThroughLoad() {
        val booking = BookingText("CH Robinson", "07:30", "14:00-16:00")

        assertEquals(booking, BookingText.of(booking.applyTo(load)))
    }

    @Test
    fun prefillsFromParserReview() {
        val review = LoadReview(
            confidence = emptyMap(),
            flags = emptySet(),
            broker = "Echo",
            pickupWindow = TimeWindowText(null, "08:00", "10:00"),
            deliveryWindow = TimeWindowText(null, "15:00", null),
        )

        assertEquals(BookingText("Echo", "08:00-10:00", "15:00"), BookingText.fromReview(review))
    }
}
