package com.truckerload.sync.telegram

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.truckerload.domain.model.Load
import com.truckerload.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TelegramReplaceConfirmTest {
    private fun load(trip: String, rate: Double = 2500.0, miles: Double = 800.0) = Load(
        id = "id-$trip",
        tripId = trip,
        date = "2026-12-01",
        totalRate = Money.fromDollars(rate),
        totalMiles = miles,
        pointA = "Dallas, TX",
        pointB = "Atlanta, GA",
        puCount = 1,
        delCount = 1,
        weekNumber = 49,
        year = 2026,
        rawMessage = "Trip ID: $trip",
        parsedAt = 1L,
        updatedAt = 1L,
    )

    @Test
    fun sameTripDifferentFieldsNeedsConfirmation() {
        assertTrue(TelegramReplaceConfirm.needsConfirmation(load("T-1"), load("T-1", rate = 2700.0)))
        assertTrue(TelegramReplaceConfirm.needsConfirmation(load("T-1"), load("t-1", miles = 900.0)))
    }

    @Test
    fun identicalOrDifferentTripDoesNotAsk() {
        assertFalse(TelegramReplaceConfirm.needsConfirmation(load("T-1"), load("T-1")))
        assertFalse(TelegramReplaceConfirm.needsConfirmation(load("T-1"), load("T-2", rate = 2700.0)))
    }

    @Test
    fun pendingLoadSurvivesRoundTripThroughPrefs() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val prefs = context.getSharedPreferences("replace_test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val store = PendingReplaceStore(prefs)
        val incoming = load("T-9", rate = 3100.0)
        store.save("42", listOf(incoming))
        val restored = store.load("42")
        assertEquals(1, restored.size)
        assertEquals("T-9", restored[0].tripId)
        assertEquals(incoming.totalRate, restored[0].totalRate)
        assertEquals("Trip ID: T-9", restored[0].rawMessage)
        store.clear("42")
        assertTrue(store.load("42").isEmpty())
    }

    @Test
    fun callbackIdsAreRecognized() {
        assertTrue(TelegramReplaceConfirm.isReplaceCallback("rp:replace"))
        assertTrue(TelegramReplaceConfirm.isReplaceCallback("rp:keep"))
        assertFalse(TelegramReplaceConfirm.isReplaceCallback("rc:ok"))
    }
}
