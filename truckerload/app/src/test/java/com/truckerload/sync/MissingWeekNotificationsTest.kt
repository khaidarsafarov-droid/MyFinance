package com.truckerload.sync

import android.Manifest
import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.truckerload.R
import com.truckerload.presentation.MainActivity
import com.truckerload.presentation.navigation.Routes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Audit G5-08 (critical #8): paycheck/diesel reminders open the right screen and don't clash. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MissingWeekNotificationsTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun tapOpensTheMatchingAddScreen_withSeparatePendingIntents() {
        val paycheck = MissingWeekNotifications.build(
            context,
            SmartNotificationWorker.ID_PAYCHECK,
            "Add paycheck",
            "Week 47",
            Routes.ADD_PAYCHECK,
        )
        val diesel = MissingWeekNotifications.build(
            context,
            SmartNotificationWorker.ID_DIESEL,
            "Add diesel",
            "Week 47",
            Routes.ADD_DIESEL,
        )
        val paycheckIntent = shadowOf(paycheck.contentIntent).savedIntent
        val dieselIntent = shadowOf(diesel.contentIntent).savedIntent
        assertEquals(MainActivity::class.java.name, paycheckIntent.component?.className)
        assertEquals(Routes.ADD_PAYCHECK, paycheckIntent.getStringExtra(MainActivity.EXTRA_ROUTE))
        assertEquals(Routes.ADD_DIESEL, dieselIntent.getStringExtra(MainActivity.EXTRA_ROUTE))
        assertNotEquals(paycheck.contentIntent, diesel.contentIntent)
        assertNotEquals(
            shadowOf(paycheck.contentIntent).requestCode,
            shadowOf(diesel.contentIntent).requestCode,
        )
    }

    @Test
    fun smallIconIsTheMonochromeAppIcon_notTheSystemInfoIcon() {
        val n = MissingWeekNotifications.build(context, 1, "t", "b", Routes.ADD_PAYCHECK)
        assertEquals(R.drawable.ic_stat_truckorig, n.smallIcon.resId)
        assertEquals(0xFFD6BC85.toInt(), n.color)
    }

    @Test
    fun withoutNotificationPermission_canPostIsFalse() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertFalse(MissingWeekNotifications.canPost(app))
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertTrue(MissingWeekNotifications.canPost(app))
    }
}
