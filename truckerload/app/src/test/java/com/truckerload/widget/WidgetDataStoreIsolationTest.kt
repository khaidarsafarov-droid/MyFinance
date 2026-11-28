package com.truckerload.widget

import com.truckerload.data.preferences.AuthStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WidgetDataStoreIsolationTest {

    @Before
    fun pauseBackgroundWidgetRefresh() {
        // Widget refreshes finish on IO now. A background refresh saving empty stats
        // while this test runs would overwrite the handed-over legacy values.
        WidgetRefresh.pausedForTests = true
        WidgetRefresh.awaitIdleForTests()
    }

    @After
    fun resumeBackgroundWidgetRefresh() {
        WidgetRefresh.pausedForTests = false
    }

    @Test
    fun statsStayWithTheSingleDeviceProfile() {
        val context = RuntimeEnvironment.getApplication()
        val auth = AuthStore(context)
        auth.logout()

        auth.login(userId = "widget_user_a", email = "a@example.com", rememberMe = true)
        WidgetDataStore.save(
            context,
            WidgetStats(
                loadsCount = 3,
                avgCpm = 2.0,
                totalMiles = 100.0,
                totalLoadRate = 200.0,
                netProfit = 150.0,
                weekLabel = "A",
                statsLine = "a",
                updatedAtMillis = 10L,
            ),
        )

        auth.login(userId = "widget_user_b", email = "b@example.com", rememberMe = true)
        WidgetDataStore.save(
            context,
            WidgetStats(
                loadsCount = 9,
                avgCpm = 3.0,
                totalMiles = 900.0,
                totalLoadRate = 900.0,
                netProfit = 700.0,
                weekLabel = "B",
                statsLine = "b",
                updatedAtMillis = 20L,
            ),
        )

        assertEquals("widget_user_a", auth.currentUserIdOrNull())
        assertEquals(9, WidgetDataStore.load(context).loadsCount)
        assertEquals("B", WidgetDataStore.load(context).weekLabel)
    }

    @Test
    fun legacyCacheIsHandedOverOnlyOnce() {
        val context = RuntimeEnvironment.getApplication()
        val legacy = context.getSharedPreferences("truckerload_widget", android.content.Context.MODE_PRIVATE)
        legacy.edit().putInt("loads_count", 4).putLong("updated_at", 5L).commit()
        AuthStore(context).logout()

        assertEquals(4, WidgetDataStore.load(context).loadsCount)
        assertEquals(true, legacy.all.isEmpty())
    }
}
