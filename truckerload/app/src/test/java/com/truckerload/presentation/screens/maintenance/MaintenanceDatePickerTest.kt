package com.truckerload.presentation.screens.maintenance

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.truckerload.presentation.theme.TruckerLoadTheme
import com.truckerload.utils.utcDatePickerMillisToDateString
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.util.TimeZone

/** Audit G5-02/03: the maintenance date must not shift a day in US time zones. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp")
class MaintenanceDatePickerTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var savedZone: TimeZone

    @Before
    fun setUp() {
        savedZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(savedZone)
    }

    @Test
    fun initialMillis_isUtcMidnightOfTheSameCalendarDay() {
        val millis = isoDatePickerInitialMillis("2026-11-15")
        assertEquals("2026-11-15", utcDatePickerMillisToDateString(millis))
    }

    @Test
    fun emptyInitial_eveningInUs_fallsBackToLocalToday_notUtcTomorrow() {
        // 9 PM in New York on Nov 28 is already Nov 29 in UTC; the picker must still show Nov 28.
        val localToday = LocalDate.of(2026, 11, 28)
        val millis = isoDatePickerInitialMillis("", today = localToday)
        assertEquals("2026-11-28", utcDatePickerMillisToDateString(millis))
        val broken = isoDatePickerInitialMillis("not-a-date", today = localToday)
        assertEquals("2026-11-28", utcDatePickerMillisToDateString(broken))
    }

    @Test
    fun saveKeepsTheCalendarDayInUsTimezone() {
        var picked: String? = null
        composeRule.setContent {
            TruckerLoadTheme(darkTheme = true, dynamicColor = false, reduceMotion = true) {
                IsoDatePickerDialog(initial = "2026-11-15", onDismiss = {}, onConfirm = { picked = it })
            }
        }
        assertNull(picked)
        composeRule.onNodeWithText("Save").performClick()
        assertEquals("2026-11-15", picked)
    }
}
