package com.truckerload.sync.telegram

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TelegramPaycheckDuplicateTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun pendingPaycheckSurvivesInPrefsUntilSaveAnyway() {
        val prefs = context.getSharedPreferences("paycheck_dup_test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val store = PendingPaycheckStore(prefs)
        val pending = PendingPaycheck(
            netAmount = 4040.30,
            grossAmount = 4500.0,
            driverName = "K",
            weekStartDateHint = "2026-12-07",
            messageDateSeconds = 1_765_000_000L,
            rawText = "Grand Total 4040.30",
            sourceFileName = "settlement.pdf",
        )
        store.save("42", pending)
        val restored = PendingPaycheckStore(prefs).load("42")
        assertEquals(pending, restored)
        assertNull(store.load("other"))
        store.clear("42")
        assertNull(store.load("42"))
    }

    @Test
    fun saveAnywayCallbackIsRecognized() {
        assertTrue(TelegramPaycheckDuplicate.isPaycheckCallback("pc:save"))
        assertFalse(TelegramPaycheckDuplicate.isPaycheckCallback("rp:replace"))
    }
}
