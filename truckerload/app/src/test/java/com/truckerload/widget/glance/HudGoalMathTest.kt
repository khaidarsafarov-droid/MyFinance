package com.truckerload.widget.glance

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.truckerload.R
import com.truckerload.domain.goal.PaceStatus
import com.truckerload.widget.WidgetStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class HudGoalMathTest {

    private val today = LocalDate.of(2026, 10, 21)

    @Test
    fun percent_99_6_staysUnder100_andGoalIsNotMet() {
        val goal = 10_000.0
        val gross = 9_960.0
        assertFalse(HudGoalMath.goalMet(gross, goal))
        assertEquals(99, HudGoalMath.percent(gross, goal))
        assertTrue(HudGoalMath.percent(gross, goal) < 100)
        assertTrue(HudGoalMath.fraction(gross, goal) < 1f)

        val model = model(gross = gross, goal = goal, stalePercent = 100f)
        assertFalse(model.goalMet)
        assertEquals("99%", model.texts.percent)
        assertTrue(model.fraction < 1f)
        assertFalse(model.texts.percent.startsWith("100"))
    }

    @Test
    fun percent_100_isMet_evenIfTheStoredPercentIsLow() {
        val goal = 10_000.0
        assertTrue(HudGoalMath.goalMet(goal, goal))
        assertEquals(100, HudGoalMath.percent(goal, goal))
        assertEquals(1f, HudGoalMath.fraction(goal, goal), 0.0001f)

        val model = model(gross = goal, goal = goal, stalePercent = 99.6f)
        assertTrue(model.goalMet)
        assertEquals("100%", model.texts.percent)
        assertEquals(1f, model.fraction, 0.0001f)
    }

    @Test
    fun hiddenGross_masksMoney_andHiddenGoalDropsTheArc() {
        val context = context()
        val hidden = context.getString(R.string.widget_amount_hidden)
        val masked = model(
            gross = 2_500.0,
            goal = 5_000.0,
            prefs = HudDisplayPrefs(showGross = false, showPace = true, showGoal = true),
        )
        assertEquals(hidden, masked.texts.grossFull)
        assertEquals(hidden, masked.texts.grossShort)
        assertTrue(masked.texts.goalFull.contains(hidden))
        assertTrue(masked.texts.rpm.contains(hidden))
        assertFalse(masked.texts.grossFull.contains("2"))

        val noGoal = model(
            gross = 12_000.0,
            goal = 10_000.0,
            prefs = HudDisplayPrefs(showGross = true, showPace = true, showGoal = false),
        )
        assertFalse(noGoal.goalMet)
        assertEquals(0f, noGoal.fraction, 0.0001f)
        assertEquals("—", noGoal.texts.percent)
        assertEquals("", noGoal.texts.goalFull)
    }

    @Test
    fun hiddenPace_omitsAhead_andPaceWithoutAGoalStaysBlank() {
        val ahead = model(gross = 4_000.0, goal = 10_000.0, pace = PaceStatus.AHEAD.name).texts.secondFull.orEmpty()
        assertTrue(ahead.contains("ahead"))

        val quiet = model(
            gross = 4_000.0,
            goal = 10_000.0,
            pace = PaceStatus.AHEAD.name,
            prefs = HudDisplayPrefs(showGross = true, showPace = false, showGoal = true),
        ).texts.secondFull.orEmpty()
        assertFalse(quiet.contains("ahead"))
        assertTrue(quiet.contains("left"))
    }

    private fun model(
        gross: Double,
        goal: Double,
        stalePercent: Float = 0f,
        pace: String = "",
        prefs: HudDisplayPrefs = HudDisplayPrefs(),
    ): HudModel {
        val stats = WidgetStats(
            totalLoadRate = gross,
            weeklyProfitGoal = goal,
            goalProgressPercent = stalePercent,
            goalRemainingAmount = (goal - gross).coerceAtLeast(0.0),
            goalPaceStatus = pace,
            updatedAtMillis = 1L,
        )
        return hudModel(context(), stats, stats, today = today, prefs = prefs)
    }

    private fun context(): Context = ApplicationProvider.getApplicationContext()
}
