package com.truckerload.sync

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.truckerload.domain.model.Load
import com.truckerload.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** /undo and /rate target survives an app restart because it is stored in SharedPreferences. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TelegramLastLoadPersistenceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun load(id: String, trip: String) = Load(
        id = id,
        tripId = trip,
        date = "2026-12-01",
        totalRate = Money.fromDollars(2000.0),
        totalMiles = 500.0,
        pointA = "A",
        pointB = "B",
        puCount = 1,
        delCount = 1,
        weekNumber = 49,
        year = 2026,
        rawMessage = "",
        parsedAt = 1L,
        updatedAt = 1L,
    )

    @Test
    fun lastLoadIsReadBackFromDiskStoredPrefs() {
        TelegramLastLoad.clear(context)
        TelegramLastLoad.remember(context, load("L1", "T-100"))
        // Simulate a restart: read straight from the persisted prefs file, not from memory.
        val prefs = context.getSharedPreferences("telegram_last_load", Context.MODE_PRIVATE)
        assertEquals("L1", prefs.getString("id", null))
        assertEquals("T-100", prefs.getString("trip", null))
        assertEquals("L1", TelegramLastLoad.id(context))
        assertEquals("T-100", TelegramLastLoad.tripId(context))
    }

    @Test
    fun newerLoadReplacesTheTargetAndClearRemovesIt() {
        TelegramLastLoad.remember(context, load("L1", "T-100"))
        TelegramLastLoad.remember(context, load("L2", "T-200"))
        assertEquals("L2", TelegramLastLoad.id(context))
        TelegramLastLoad.clear(context)
        assertNull(TelegramLastLoad.id(context))
        assertNull(TelegramLastLoad.tripId(context))
    }
}
