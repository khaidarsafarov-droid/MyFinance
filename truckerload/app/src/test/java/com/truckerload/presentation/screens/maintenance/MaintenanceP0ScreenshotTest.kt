package com.truckerload.presentation.screens.maintenance

import android.graphics.Bitmap
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.truckerload.domain.model.MaintenanceProgress
import com.truckerload.domain.model.MaintenanceReminderType
import com.truckerload.domain.model.MaintenanceTask
import com.truckerload.presentation.theme.BentoGlassTheme
import com.truckerload.presentation.theme.TruckerLoadTheme
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.File
import java.io.FileOutputStream

/** Robolectric renders of the P0 maintenance changes. Writes PNGs when the directory exists. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h800dp")
class MaintenanceP0ScreenshotTest {

    @Test
    fun captureDoneDialog() {
        capture("p0-after-done-dialog-en.png") {
            MaintenanceDoneDialog(
                pending = MaintenancePendingDone(7L, "Oil change", "110000"),
                isSaving = false,
                errorKey = null,
                onOdometerChange = {},
                onDone = {},
                onLogVisit = {},
                onDismiss = {},
            )
        }
    }

    @Test
    @Config(qualifiers = "ru-rRU-w390dp-h800dp")
    fun captureDoneDialogRussian() {
        capture("p0-after-done-dialog-ru.png") {
            MaintenanceDoneDialog(
                pending = MaintenancePendingDone(7L, "Замена масла", "110000"),
                isSaving = false,
                errorKey = null,
                onOdometerChange = {},
                onDone = {},
                onLogVisit = {},
                onDismiss = {},
            )
        }
    }

    @Test
    fun captureReminderWithEdit() {
        val progress = MaintenanceProgress(
            task = MaintenanceTask(
                id = 7L,
                title = "Oil change",
                startDate = "2026-09-01",
                reminderType = MaintenanceReminderType.MILES,
                intervalMiles = 10_000.0,
                odometerAtStart = 100_000.0,
            ),
            milesDrivenSinceStart = 2_000.0,
            estimatedOdometer = 102_000.0,
            targetOdometer = 110_000.0,
            milesRemaining = 8_000.0,
            daysRemaining = null,
            isDue = false,
            loadsCounted = 3,
            progressFraction = 0.2f,
        )
        capture("p0-after-reminder-card-en.png") {
            Column(modifier = Modifier.padding(16.dp)) {
                MaintenanceTasksSection(
                    activeProgress = listOf(progress),
                    completedTasks = emptyList(),
                    onAddTask = {},
                    onCompleteTask = {},
                    onDeleteTask = {},
                    onEditTask = {},
                )
            }
        }
    }

    private fun capture(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent {
            TruckerLoadTheme(darkTheme = true, dynamicColor = false, reduceMotion = true) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(BentoGlassTheme.ScreenBackground),
                ) {
                    content()
                }
            }
        }
        repeat(8) { shadowOf(Looper.getMainLooper()).idle() }
        val dialogWindow = ShadowDialog.getLatestDialog()?.window
        val decor = dialogWindow?.decorView ?: activity.window.decorView
        val width = decor.width.takeIf { it > 0 } ?: 390
        val height = decor.height.takeIf { it > 0 } ?: 800
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
        )
        decor.layout(0, 0, width, height)
        repeat(4) { shadowOf(Looper.getMainLooper()).idle() }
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
