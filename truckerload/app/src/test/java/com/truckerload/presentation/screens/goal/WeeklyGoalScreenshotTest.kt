package com.truckerload.presentation.screens.goal

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.truckerload.domain.goal.PaceStatus
import com.truckerload.domain.goal.WeeklyDayPlan
import com.truckerload.domain.goal.WeeklyGoalCalculator
import com.truckerload.domain.goal.WeeklyGoalProgress
import com.truckerload.domain.money.Money
import com.truckerload.presentation.theme.TruckerLoadTheme
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the weekly-goal preview off the emulator so light and dark pixels
 * can be checked without a hardware GPU. Not a golden-image test.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "ru-rRU-w390dp-h844dp")
class WeeklyGoalScreenshotTest {

    @Test
    fun lightHeroIsIndigo() {
        val bitmap = capture(dark = false, name = "weekly-goal-light.png")
        assertIndigoHero(bitmap)
    }

    @Test
    fun ownerCaseLightAndDark() {
        val progress = ownerProgress()
        val dayPlan = ownerDayPlan()
        capture(
            dark = false,
            name = "weekly-goal-light.png",
            progress = progress,
            dayPlan = dayPlan,
            reviewName = "after-light.png",
        )
        val dark = capture(
            dark = true,
            name = "weekly-goal-dark.png",
            progress = progress,
            dayPlan = dayPlan,
            reviewName = "after-dark.png",
        )
        assertIndigoHero(dark)
    }

    @Test
    fun darkHeroIsIndigo() {
        val bitmap = capture(dark = true, name = "weekly-goal-dark.png")
        assertIndigoHero(bitmap)
    }

    private fun assertIndigoHero(bitmap: Bitmap) {
        val pixel = bitmap.getPixel(bitmap.width / 2, (bitmap.height * 0.12f).toInt())
        assertTrue(
            "hero should be midnight navy, was ${Integer.toHexString(pixel)}",
            Color.blue(pixel) >= 48 &&
                Color.blue(pixel) > Color.red(pixel) &&
                Color.blue(pixel) > Color.green(pixel) &&
                Color.red(pixel) < 60 &&
                Color.green(pixel) < 60,
        )
    }

    private fun capture(
        dark: Boolean,
        name: String,
        progress: WeeklyGoalProgress = previewProgress(),
        dayPlan: List<com.truckerload.domain.goal.DayPlanRow> = WeeklyDayPlan.rows(
            weekStart = LocalDate.of(2026, 10, 18),
            today = LocalDate.of(2026, 10, 18),
            grossCentsByDate = mapOf(LocalDate.of(2026, 10, 18) to 99_090L),
            dailyPlanNorm = WeeklyDayPlan.dailyNorm(Money.fromDollars(13_000.0)),
            targetAmount = Money.fromDollars(13_000.0),
        ),
        reviewName: String? = null,
    ): Bitmap {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent {
            TruckerLoadTheme(darkTheme = dark, dynamicColor = false, reduceMotion = true) {
                WeeklyGoalContent(
                    progress = progress,
                    dayPlan = dayPlan,
                    motionSettled = true,
                    isEditingGoal = false,
                    goalInput = "",
                    goalError = null,
                    isSavingGoal = false,
                    suggestedGoals = emptyList(),
                    onStartEdit = {},
                    onGoalInputChange = {},
                    onSaveGoal = {},
                    onCancelEdit = {},
                    onSuggestedGoal = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        val decor = activity.window.decorView
        val width = decor.width.takeIf { it > 0 } ?: 390
        val height = decor.height.takeIf { it > 0 } ?: 844
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
        )
        decor.layout(0, 0, width, height)
        repeat(4) { shadowOf(Looper.getMainLooper()).idle() }
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        decor.draw(android.graphics.Canvas(bitmap))
        save(bitmap, name)
        if (reviewName != null) {
            save(bitmap, reviewName, File("/workspace/daily-plan-review/renders"))
        }
        return bitmap
    }

    private fun save(bitmap: Bitmap, name: String, vararg dirs: File) {
        val targets = dirs.toList().ifEmpty { listOf(File("/tmp"), File("/opt/cursor/artifacts")) }
        targets.forEach { dir ->
            runCatching {
                dir.mkdirs()
                FileOutputStream(File(dir, name)).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
            }
        }
    }

    private fun ownerProgress(): WeeklyGoalProgress = WeeklyGoalProgress(
        targetAmount = Money.fromDollars(15_000.0),
        currentGross = Money.fromCents(808_292L),
        progressPercent = WeeklyGoalCalculator.displayPercent(808_292L, 1_500_000L),
        remainingAmount = Money.fromCents(691_708L),
        daysActiveCalendar = 1,
        daysRemainingInWeek = 7,
        totalActiveDays = 1.0,
        actualDailyYield = Money.fromCents(202_073L),
        dailyTargetNeeded = Money.fromCents(98_815L),
        expectedGrossByNow = Money.fromCents(214_286L),
        paceStatus = PaceStatus.AHEAD,
        weekLabel = "ноя 29 – дек 5, 2026",
        weekNumber = 49,
        year = 2026,
    )

    private fun ownerDayPlan() = WeeklyDayPlan.rows(
        weekStart = LocalDate.of(2026, 11, 29),
        today = LocalDate.of(2026, 11, 29),
        grossCentsByDate = (0L..3L).associate { offset ->
            LocalDate.of(2026, 11, 29).plusDays(offset) to 202_073L
        },
        dailyPlanNorm = WeeklyDayPlan.dailyNorm(Money.fromCents(1_500_000L)),
        targetAmount = Money.fromCents(1_500_000L),
    )

    private fun previewProgress(): WeeklyGoalProgress = WeeklyGoalProgress(
        targetAmount = Money.fromDollars(13_000.0),
        currentGross = Money.fromDollars(990.90),
        progressPercent = 7.62f,
        remainingAmount = Money.fromDollars(12_009.10),
        daysActiveCalendar = 1,
        daysRemainingInWeek = 7,
        totalActiveDays = 1.0,
        actualDailyYield = Money.fromDollars(990.90),
        dailyTargetNeeded = Money.fromCents(171_559L),
        expectedGrossByNow = Money.fromDollars(1_857.0),
        paceStatus = PaceStatus.BEHIND,
        weekLabel = "окт 18 – окт 24, 2026",
        weekNumber = 43,
        year = 2026,
    )
}
