package com.truckerload.sync

import androidx.test.core.app.ApplicationProvider
import com.truckerload.domain.maintenance.MaintenanceReminderPlanner.Occurrence
import com.truckerload.domain.maintenance.MaintenanceReminderPlanner.QuietWindow
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 7#16: quiet hours cached in device-protected storage for a locked-phone Snooze. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MaintenanceAlarmStoreQuietTest {

    @Test
    fun quietWindow_defaultsToDisabled_andRoundTrips() {
        val store = MaintenanceAlarmStore(ApplicationProvider.getApplicationContext())
        assertEquals(QuietWindow(), store.readQuietWindow())

        val quiet = QuietWindow(enabled = true, startMinutes = 22 * 60, endMinutes = 6 * 60)
        store.writeQuietWindow(quiet)
        assertEquals(quiet, store.readQuietWindow())

        store.writeQuietWindow(QuietWindow(enabled = false, startMinutes = 60, endMinutes = 120))
        assertEquals(QuietWindow(enabled = false, startMinutes = 60, endMinutes = 120), store.readQuietWindow())
    }

    @Test
    fun quietWindow_survivesUserWrites_andIsNotListedAsAUser() {
        val store = MaintenanceAlarmStore(ApplicationProvider.getApplicationContext())
        val quiet = QuietWindow(enabled = true, startMinutes = 21 * 60, endMinutes = 7 * 60)
        store.writeQuietWindow(quiet)
        val alarm = Occurrence(
            alarmId = 5L,
            taskId = 5L,
            triggerAtMillis = 1_800_000_000_000L,
            cycleKey = "k",
            title = "Oil",
            alerts = true,
            replay = false,
        )
        store.write("u1", MaintenanceAlarmStore.UserAlarms(alarms = listOf(alarm)))

        assertEquals(quiet, store.readQuietWindow())
        assertEquals(listOf("u1" to alarm), store.allAlarms())
        assertEquals(listOf(alarm), store.read("u1").alarms)
    }
}
