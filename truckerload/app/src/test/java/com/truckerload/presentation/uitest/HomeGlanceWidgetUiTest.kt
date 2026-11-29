package com.truckerload.presentation.uitest

import android.content.Context
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasContentDescription
import androidx.glance.testing.unit.hasText
import androidx.glance.testing.unit.hasTextEqualTo
import androidx.test.core.app.ApplicationProvider
import com.truckerload.widget.WidgetStats
import com.truckerload.widget.glance.CabinSize2x2
import com.truckerload.widget.glance.CabinSize4x2
import com.truckerload.widget.glance.HudBody
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Home-screen Glance widget composition. The square and wide receivers both
 * paint the Dashboard HUD [HudBody]; these tests feed it demo week stats and the empty
 * default (no goal, no loads).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HomeGlanceWidgetUiTest {

    @Test
    fun squareWidget_showsDemoGrossAndGoal() = runGlanceAppWidgetUnitTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        setAppWidgetSize(CabinSize2x2)
        provideComposable {
            HudBody(
                context = context,
                shown = demoWeek(),
                week = demoWeek(),
                selectedOffset = 0,
            )
        }
        awaitIdle()
        onNode(hasTextEqualTo("$2,500")).assertExists()
        onNode(hasTextEqualTo("50%")).assertExists()
        onNode(hasContentDescription("Camera")).assertExists()
        onNode(hasContentDescription("Scanner")).assertExists()
    }

    @Test
    fun wideWidget_showsDemoGrossAndCamera() = runGlanceAppWidgetUnitTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        setAppWidgetSize(CabinSize4x2)
        provideComposable {
            HudBody(
                context = context,
                shown = demoWeek(),
                week = demoWeek(),
                selectedOffset = 1,
            )
        }
        awaitIdle()
        onNode(hasTextEqualTo("$2,500")).assertExists()
        onNode(hasTextEqualTo("Goal $5,000")).assertExists()
        onNode(hasTextEqualTo("$2,500 left")).assertExists()
        onNode(hasContentDescription("Camera")).assertExists()
        onNode(hasContentDescription("Diesel")).assertExists()
    }

    @Test
    fun emptyState_showsNoGoalSet() = runGlanceAppWidgetUnitTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        setAppWidgetSize(DpSize(360.dp, 190.dp))
        provideComposable {
            HudBody(
                context = context,
                shown = WidgetStats(),
                week = WidgetStats(),
                selectedOffset = 0,
            )
        }
        awaitIdle()
        onNode(hasTextEqualTo("No goal set")).assertExists()
    }

    @Test
    fun goalMet_showsCelebrationAndOverage_neverZeroLeft() = runGlanceAppWidgetUnitTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        setAppWidgetSize(CabinSize4x2)
        val met = demoWeek().copy(totalLoadRate = 6200.0, goalProgressPercent = 124f, goalRemainingAmount = 0.0)
        provideComposable {
            HudBody(context = context, shown = met, week = met, selectedOffset = 1)
        }
        awaitIdle()
        onNode(hasTextEqualTo("Goal met! 🎉")).assertExists()
        // 4×2 puts both goal lines beside the gauge, so the overage may use its short form.
        onNode(hasText("over goal")).assertExists()
        onNode(hasText("+$1")).assertExists()
        onNode(hasText("$0 left")).assertDoesNotExist()
    }

    private fun demoWeek() = WidgetStats(
        loadsCount = 3,
        totalMiles = 850.0,
        totalLoadRate = 2500.0,
        weeklyProfitGoal = 5000.0,
        goalProgressPercent = 50f,
        weekLabel = "Oct 19 – Oct 25",
        updatedAtMillis = 1L,
        dayGross = listOf(0.0, 2500.0, 0.0, 0.0, 0.0, 0.0, 0.0),
        dayLoads = listOf(0, 1, 0, 0, 0, 0, 0),
    )
}
