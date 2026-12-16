package com.truckerload.data.preferences

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * QUALITY_100 #43 — theme mode survives DataStore round-trip (process death).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class SettingsDataStoreThemeTest {

    private lateinit var store: SettingsDataStore

    @Before
    fun setUp() {
        store = SettingsDataStore(RuntimeEnvironment.getApplication())
    }

    @Test
    fun saveThemeMode_roundTripsThroughGetThemeModeOnce() = runBlocking {
        store.saveThemeMode(AppThemeMode.DARK)
        assertEquals(AppThemeMode.DARK, store.getThemeModeOnce())

        store.saveThemeMode(AppThemeMode.LIGHT)
        assertEquals(AppThemeMode.LIGHT, store.getThemeModeOnce())

        store.saveThemeMode(AppThemeMode.SYSTEM)
        assertEquals(AppThemeMode.SYSTEM, store.getThemeModeOnce())
    }

    @Test
    fun language_roundTripsIncludingSpanishAndUnsetIsExplicitNull() = runBlocking {
        assertEquals(null, store.getExplicitLanguageOnce())

        store.saveLanguage(AppLanguage.ES)
        assertEquals(AppLanguage.ES, store.getLanguageOnce())
        assertEquals(AppLanguage.ES, store.getExplicitLanguageOnce())

        store.saveLanguage(AppLanguage.EN)
        assertEquals(AppLanguage.EN, store.getExplicitLanguageOnce())
    }

    @Test
    fun uxPreferences_roundTrip() = runBlocking {
        store.saveReduceMotion(true)
        store.saveOledDark(true)
        store.saveQuietHoursEnabled(true)
        store.saveQuietHoursStart(21 * 60)
        store.saveQuietHoursEnd(6 * 60)
        store.saveNotifyMissingWeek(false)
        store.saveNotifyMaintenance(false)

        assertEquals(true, store.getReduceMotionOnce())
        assertEquals(true, store.getOledDarkOnce())
        assertEquals(true, store.getQuietHoursEnabledOnce())
        assertEquals(21 * 60, store.getQuietHoursStartOnce())
        assertEquals(6 * 60, store.getQuietHoursEndOnce())
        assertEquals(false, store.getNotifyMissingWeekOnce())
        assertEquals(false, store.getNotifyMaintenanceOnce())
    }

}

