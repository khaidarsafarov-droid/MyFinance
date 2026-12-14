package com.truckerload.presentation.uitest

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.truckerload.R
import com.truckerload.data.backup.BackupRestorePreview
import com.truckerload.domain.filter.LoadFilter
import com.truckerload.domain.model.MaintenanceProgress
import com.truckerload.domain.model.MaintenanceReminderType
import com.truckerload.domain.model.MaintenanceTask
import com.truckerload.domain.tax.AccountantExportSection
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.screens.home.HomeScreenTopBar
import com.truckerload.presentation.screens.maintenance.MaintenanceDeleteConfirm
import com.truckerload.presentation.screens.maintenance.MaintenancePendingDelete
import com.truckerload.presentation.screens.maintenance.MaintenanceTasksSection
import com.truckerload.presentation.screens.settings.RestorePreviewDialog
import com.truckerload.presentation.screens.settings.SettingsSwitchRow
import com.truckerload.presentation.screens.social.ProfileNameSection
import com.truckerload.presentation.screens.tax.TaxSendDataSheet
import com.truckerload.presentation.theme.TruckerLoadTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import java.io.File
import java.io.FileOutputStream

/**
 * Maintenance, tax send, profile name, backup confirm, home chrome, and a settings switch.
 * File pickers, the camera shutter, and map tiles stay out of this catalog.
 */
object RemainingScreenCatalog {
    fun maintenanceTasks(rule: ComposeContentTestRule) {
        val active = mutableStateOf(listOf(oilChange()))
        val pending = mutableStateOf<MaintenancePendingDelete?>(null)
        val doneRequested = mutableStateOf<Long?>(null)
        show(rule, "maintenance") {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            ) {
                doneRequested.value?.let { Text("done sheet for $it") }
                MaintenanceTasksSection(
                    activeProgress = active.value,
                    onAddTask = {
                        active.value = active.value + oilChange().copy(
                            task = MaintenanceTask(
                                id = 7L,
                                title = "Tires",
                                startDate = "2026-10-20",
                                reminderType = MaintenanceReminderType.MILES,
                                intervalMiles = 5000.0,
                                odometerAtStart = 100_000.0,
                            ),
                            isDue = false,
                        )
                    },
                    onQuickAdd = {},
                    // Done now opens a sheet on the real screen; the catalog records the request.
                    onCompleteTask = { id -> doneRequested.value = id },
                    onEditTask = {},
                    onSnoozeTask = {},
                    onDeleteTask = { id ->
                        val title = active.value.first { it.task.id == id }.task.title
                        pending.value = MaintenancePendingDelete.Task(id, title)
                    },
                )
            }
            pending.value?.let { waiting ->
                MaintenanceDeleteConfirm(
                    pending = waiting,
                    onConfirm = {
                        val id = (waiting as MaintenancePendingDelete.Task).id
                        active.value = active.value.filter { it.task.id != id }
                        pending.value = null
                    },
                    onDismiss = { pending.value = null },
                )
            }
        }
        rule.onNode(hasText("Oil change")).assertIsDisplayed()
        rule.tap(str(R.string.maintenance_mark_done))
        rule.onNode(hasText("done sheet for 42")).assertIsDisplayed()
        rule.onNode(hasText("Oil change")).assertIsDisplayed()
        // Delete lives in the card's overflow menu and asks first.
        rule.tapDescription(str(R.string.maintenance_more_actions))
        rule.tap(str(R.string.common_delete))
        rule.onNode(hasText(str(R.string.maintenance_delete_task_title))).assertIsDisplayed()
        rule.tap(str(R.string.common_cancel))
        assertTrue(rule.onAllNodes(hasText("Oil change")).fetchSemanticsNodes().isNotEmpty())
        rule.tapDescription(str(R.string.maintenance_more_actions))
        rule.tap(str(R.string.common_delete))
        rule.tap(str(R.string.common_delete))
        assertTrue(rule.onAllNodes(hasText("Oil change")).fetchSemanticsNodes().isEmpty())
        rule.tapDescription(str(R.string.maintenance_active_section))
        rule.onNode(hasText("Tires")).assertIsDisplayed()
    }

    fun taxSend(rule: ComposeContentTestRule) {
        var sent: Set<AccountantExportSection>? = null
        var open = true
        show(rule, "tax-send") {
            if (open) {
                TaxSendDataSheet(
                    year = 2026,
                    exporting = false,
                    onDismiss = { open = false },
                    onSend = {
                        sent = it
                        open = false
                    },
                )
            }
        }
        rule.tap(str(R.string.tax_send_section_loads))
        rule.tap(str(R.string.tax_send_action))
        assertEquals(
            setOf(
                AccountantExportSection.DIESEL,
                AccountantExportSection.PER_DIEM,
                AccountantExportSection.MAINTENANCE,
                AccountantExportSection.OTHER_EXPENSES,
            ),
            sent,
        )
        assertFalse(open)
    }

    fun profileName(rule: ComposeContentTestRule) {
        var saved: Pair<String, String>? = null
        show(rule, "profile-name") {
            var message by remember { mutableStateOf<String?>(null) }
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                ProfileNameSection(
                    givenName = "Alex",
                    familyName = "",
                    message = message,
                    messageIsError = false,
                    onSave = { given, family ->
                        saved = given to family
                        message = "$given $family"
                    },
                )
            }
        }
        rule.onNode(
            hasSetTextAction() and hasText(str(R.string.analytics_share_family_name), substring = true),
        ).performTextReplacement("Driver")
        rule.tap(str(R.string.common_save))
        assertEquals("Alex" to "Driver", saved)
        rule.onNode(hasText("Alex Driver")).assertIsDisplayed()
    }

    fun backupRestore(rule: ComposeContentTestRule) {
        val open = mutableStateOf(true)
        val restored = mutableStateOf(false)
        show(rule, "backup-restore") {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                TextButton(onClick = { open.value = true }) {
                    Text(str(R.string.settings_row_backup))
                }
                if (restored.value) {
                    Text(str(R.string.backup_restore_success, 3, 1, 2))
                }
            }
            if (open.value) {
                RestorePreviewDialog(
                    preview = BackupRestorePreview(
                        loads = 3,
                        paychecks = 1,
                        diesel = 2,
                        exportedAtMillis = 0L,
                        archive = false,
                    ),
                    onConfirm = {
                        open.value = false
                        restored.value = true
                    },
                    onDismiss = { open.value = false },
                )
            }
        }
        rule.onNode(hasText(str(R.string.backup_restore_confirm_title))).assertIsDisplayed()
        rule.tap(str(android.R.string.cancel))
        assertTrue(rule.onAllNodes(hasText(str(R.string.backup_restore_confirm_title))).fetchSemanticsNodes().isEmpty())
        rule.tap(str(R.string.settings_row_backup))
        rule.tap(str(R.string.backup_restore_confirm_action))
        assertTrue(restored.value)
        rule.onNode(hasText(str(R.string.backup_restore_success, 3, 1, 2), substring = true)).assertIsDisplayed()
    }

    fun homeChrome(rule: ComposeContentTestRule) {
        var menu = false
        var search = false
        var share = false
        var profile = false
        show(rule, "home-chrome") {
            HomeScreenTopBar(
                welcomeName = "Alex",
                weekLabel = "",
                filter = LoadFilter.THIS_WEEK,
                openDrawer = { menu = true },
                onSearchToggle = { search = true },
                onShare = { share = true },
                onAvatar = { profile = true },
            )
        }
        rule.onNode(hasText(str(R.string.home_brand_title))).assertIsDisplayed()
        rule.tapDescription(str(R.string.common_menu))
        rule.tapDescription(str(R.string.home_cd_search))
        rule.tapDescription(str(R.string.period_report_share))
        rule.tapDescription(str(R.string.privacy_badge_device_only))
        assertTrue(menu         assertTrue(menu && search && share && profile)        assertTrue(menu && search && share && profile) search         assertTrue(menu && search && share && profile)        assertTrue(menu && search && share && profile) share)
    }

    fun settingsSwitch(rule: ComposeContentTestRule) {
        val themeOn = mutableStateOf(false)
        show(rule, "settings-switch") {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                SettingsSwitchRow(
                    icon = AppIcons.Palette,
                    title = str(R.string.settings_theme_title),
                    subtitle = str(R.string.settings_theme_title),
                    checked = themeOn.value,
                    onCheckedChange = { themeOn.value = it },
                )
            }
        }
        assertFalse(themeOn.value)
        rule.tap(str(R.string.settings_theme_title))
        assertTrue(themeOn.value)
        rule.tap(str(R.string.settings_theme_title))
        assertFalse(themeOn.value)
    }

    private fun oilChange() = MaintenanceProgress(
        task = MaintenanceTask(
            id = 42L,
            title = "Oil change",
            startDate = "2026-09-01",
            reminderType = MaintenanceReminderType.MILES,
            intervalMiles = 2000.0,
            odometerAtStart = 100_000.0,
        ),
        milesDrivenSinceStart = 1200.0,
        estimatedOdometer = 101_200.0,
        targetOdometer = 102_000.0,
        milesRemaining = 800.0,
        daysRemaining = null,
        isDue = true,
        loadsCounted = 4,
        progressFraction = 0.6f,
    )

    private fun show(rule: ComposeContentTestRule, shot: String, content: @Composable () -> Unit) {
        rule.setContent {
            TruckerLoadTheme(darkTheme = false, dynamicColor = false, reduceMotion = true) {
                content()
            }
        }
        rule.waitForIdle()
        saveShot(rule, shot)
    }

    private fun ComposeContentTestRule.tap(label: String) = tapMatch(hasText(label) and hasClickAction(), hasText(label))

    private fun ComposeContentTestRule.tapDescription(label: String) = tapMatch(hasContentDescription(label), hasContentDescription(label))

    private fun ComposeContentTestRule.tapMatch(
        preferred: androidx.compose.ui.test.SemanticsMatcher,
        fallback: androidx.compose.ui.test.SemanticsMatcher,
    ) {
        waitUntil(8_000) {
            onAllNodes(preferred).fetchSemanticsNodes().isNotEmpty() ||
                onAllNodes(fallback).fetchSemanticsNodes().isNotEmpty()
        }
        val nodes = if (onAllNodes(preferred).fetchSemanticsNodes().isNotEmpty()) {
            onAllNodes(preferred)
        } else {
            onAllNodes(fallback)
        }
        runCatching { nodes.onFirst().performScrollTo() }
        nodes.onFirst().performClick()
    }

    private fun saveShot(rule: ComposeContentTestRule, name: String) {
        if (!File("src/main/AndroidManifest.xml").isFile) return
        val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
        writePng(bitmap, File("build/reports/qa-screens"), name)
        writePng(bitmap, File("../docs/qa/screens"), name)
    }

    private fun writePng(bitmap: Bitmap, dir: File, name: String) {
        dir.mkdirs()
        FileOutputStream(File(dir, "$name.png")).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun str(id: Int, vararg args: Any): String =
        ApplicationProvider.getApplicationContext<android.content.Context>().getString(id, *args)
}
