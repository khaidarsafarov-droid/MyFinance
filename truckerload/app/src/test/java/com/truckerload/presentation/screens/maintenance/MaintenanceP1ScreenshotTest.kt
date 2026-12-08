package com.truckerload.presentation.screens.maintenance

import android.graphics.Bitmap
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.truckerload.domain.model.MaintenanceArchiveEntry
import com.truckerload.domain.model.MaintenanceProgress
import com.truckerload.domain.model.MaintenanceReminderType
import com.truckerload.domain.model.MaintenanceTask
import com.truckerload.domain.money.Money
import com.truckerload.presentation.theme.BentoGlassTheme
import com.truckerload.presentation.theme.TruckerLoadTheme
import kotlinx.coroutines.flow.MutableSharedFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** Robolectric renders of the tabbed maintenance board. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h800dp")
class MaintenanceP1ScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun captureRemindersWithSoon() {
        showBoard()
        save("p1-reminders-soon-en.png")
    }

    @Test
    fun captureHistorySpend() {
        showBoard()
        compose.onNodeWithText("History and costs").performClick()
        compose.waitForIdle()
        save("p1-history-spend-en.png")
    }

    @Test
    @Config(qualifiers = "ru-rRU-w390dp-h800dp")
    fun captureRemindersRussian() {
        showBoard()
        save("p1-reminders-soon-ru.png")
    }

    private fun showBoard() {
        val soon = MaintenanceProgress(
            task = MaintenanceTask(
                id = 3L,
                title = "Oil change",
                startDate = "2026-11-01",
                reminderType = MaintenanceReminderType.MILES,
                intervalMiles = 25_000.0,
                odometerAtStart = 400_000.0,
            ),
            milesDrivenSinceStart = 24_000.0,
            estimatedOdometer = 424_000.0,
            targetOdometer = 425_000.0,
            milesRemaining = 1_000.0,
            daysRemaining = null,
            isDue = false,
            isDueSoon = true,
            loadsCounted = 4,
            progressFraction = 0.96f,
        )
        val visit = MaintenanceArchiveEntry(
            id = 1L,
            serviceName = "Oil change",
            serviceDate = "2026-12-02",
            description = "Oil change",
            amount = Money.fromDollars(420.0),
            odometerMiles = 424_000.0,
        )
        compose.setContent {
            TruckerLoadTheme(darkTheme = true, dynamicColor = false, reduceMotion = true) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(BentoGlassTheme.ScreenBackground),
                ) {
                    MaintenanceBoard(
                        padding = PaddingValues(),
                        taskSaved = MutableSharedFlow(),
                        activeProgress = listOf(soon),
                        completedTasks = emptyList(),
                        archive = listOf(visit),
                        yearMiles = 12_000.0,
                        truckMiles = 424_000.0,
                        truckCalibratedAt = 1_765_000_000_000L,
                        isProcessingPhoto = false,
                        onAddTask = {},
                        onCompleteTask = {},
                        onDeleteTask = {},
                        onEditTask = {},
                        onAddArchive = {},
                        onDeleteVisit = {},
                        onOpenPhoto = {},
                        onEditVisit = {},
                        onCalibrate = {},
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    private fun save(name: String) {
        val decor = compose.activity.window.decorView
        val width = decor.width.takeIf { it > 0 } ?: 1080
        val height = decor.height.takeIf { it > 0 } ?: 1920
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
        )
        decor.layout(0, 0, width, height)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        decor.draw(android.graphics.Canvas(bitmap))
        listOf(File("/opt/cursor/artifacts"), File("/tmp")).forEach { dir ->
            runCatching {
                dir.mkdirs()
                FileOutputStream(File(dir, name)).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
            }
        }
    }
}
