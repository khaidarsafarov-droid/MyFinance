package com.truckerload.presentation.uitest

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.truckerload.R
import com.truckerload.data.preferences.RpmThresholds
import com.truckerload.domain.expense.MiscExpenseFields
import com.truckerload.domain.model.Diesel
import com.truckerload.domain.model.Load
import com.truckerload.domain.model.MiscExpense
import com.truckerload.domain.model.Paycheck
import com.truckerload.domain.money.Money
import com.truckerload.domain.money.UnitPrice
import com.truckerload.presentation.components.ConfirmDeleteDialog
import com.truckerload.presentation.components.LoadCard
import com.truckerload.presentation.components.MapSkeleton
import com.truckerload.presentation.components.SoftAppPageScaffold
import com.truckerload.presentation.components.SoftBottomBarTabs
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.navigation.Routes
import com.truckerload.presentation.screens.add.AddLoadManualForm
import com.truckerload.presentation.screens.add.ManualLoadFields
import com.truckerload.presentation.screens.diesel.DieselFillCard
import com.truckerload.presentation.screens.expenses.MiscExpenseDeleteConfirmDialog
import com.truckerload.presentation.screens.expenses.MiscExpenseEditorState
import com.truckerload.presentation.screens.paycheck.PaycheckCard
import com.truckerload.presentation.screens.paycheck.PaycheckRow
import com.truckerload.presentation.screens.settings.PrivacySettingsSection
import com.truckerload.presentation.screens.settings.SettingsNavRow
import com.truckerload.presentation.theme.TruckerLoadTheme
import com.truckerload.presentation.utils.MoneyFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import java.io.File
import java.io.FileOutputStream

/**
 * Journals, tabs, settings rows, and the load form. No Play map tiles and no camera hardware.
 */
object JournalControlCatalog {
    fun bottomTabs(rule: ComposeContentTestRule) {
        var route = Routes.HOME
        show(rule, "bottom-tabs") {
            var current by remember { mutableStateOf(Routes.HOME) }
            SoftBottomBarTabs(
                currentRoute = current,
                onNavigate = {
                    current = it
                    route = it
                },
                overdueCount = 2,
            )
        }
        rule.tap(str(R.string.nav_stats))
        assertEquals(Routes.STATS, route)
        rule.tap(str(R.string.nav_profile))
        assertEquals(Routes.PROFILE, route)
        rule.tap(str(R.string.nav_home))
        assertEquals(Routes.HOME, route)
    }

    @OptIn(ExperimentalMaterial3Api::class)
    fun settingsSheets(rule: ComposeContentTestRule) {
        val opened = mutableListOf<String>()
        show(rule, "settings-rows") {
            var sheet by remember { mutableStateOf<String?>(null) }
            Column(Modifier.padding(8.dp)) {
                settingsRows.forEach { row ->
                    SettingsNavRow(
                        icon = row.icon,
                        title = str(row.title),
                        subtitle = str(row.subtitle),
                        onClick = {
                            opened += row.id
                            sheet = row.id
                        },
                    )
                }
            }
            val open = sheet
            if (open != null) {
                val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                ModalBottomSheet(onDismissRequest = { sheet = null }, sheetState = sheetState) {
                    Text(str(settingsRows.first { it.id == open }.title))
                    if (open == "privacy") {
                        PrivacySettingsSection()
                    }
                    TextButton(onClick = { sheet = null }) {
                        Text(str(R.string.common_cancel))
                    }
                }
            }
        }
        settingsRows.forEach { row ->
            rule.tap(str(row.title))
            rule.onNodeWithText(str(R.string.common_cancel)).assertIsDisplayed()
            rule.tap(str(R.string.common_cancel))
            assertTrue(rule.onAllNodes(hasText(str(R.string.common_cancel))).fetchSemanticsNodes().isEmpty())
        }
        assertEquals(settingsRows.map { it.id }, opened)
    }

    fun expenseJournal(rule: ComposeContentTestRule) {
        val draft = MiscExpenseEditorState(
            amountText = "12.50",
            description = "Scales",
            dateIso = "2026-10-20",
        )
        show(rule, "expenses") {
            var entries by remember { mutableStateOf(listOf<MiscExpense>()) }
            var deleteId by remember { mutableStateOf<Int?>(null) }
            var nextId by remember { mutableIntStateOf(1) }
            Column(Modifier.padding(16.dp)) {
                val total = MoneyFormat.formatCurrency(entries.sumOf { it.amount.cents } / 100.0, decimals = 2)
                Text("Total $total")
                entries.forEach { expense ->
                    TextButton(onClick = { deleteId = expense.id }) { Text(expense.description) }
                }
                TextButton(onClick = {
                    val error = MiscExpenseFields.validate(draft.amountText, draft.description, draft.dateIso)
                    val dollars = MiscExpenseFields.parseAmount(draft.amountText)
                    if (error == null && dollars != null) {
                        entries = entries + MiscExpense(
                            id = nextId++,
                            amount = Money.fromDollars(dollars),
                            description = draft.description,
                            date = draft.dateIso,
                            createdAt = 1L,
                            updatedAt = 1L,
                        )
                    }
                }) { Text(str(R.string.common_save)) }
            }
            if (deleteId != null) {
                MiscExpenseDeleteConfirmDialog(
                    onDismiss = { deleteId = null },
                    onConfirm = {
                        entries = entries.filterNot { it.id == deleteId }
                        deleteId = null
                    },
                )
            }
        }
        rule.tap(str(R.string.common_save))
        rule.onNodeWithText("Scales").assertIsDisplayed()
        rule.onNodeWithText("Total ${MoneyFormat.formatCurrency(12.50, decimals = 2)}").assertIsDisplayed()
        rule.tap("Scales")
        rule.onNodeWithText(str(R.string.misc_expense_delete_title)).assertIsDisplayed()
        rule.tap(str(R.string.common_cancel))
        rule.onNodeWithText("Scales").assertIsDisplayed()
        rule.tap("Scales")
        rule.tap(str(R.string.common_delete))
        assertTrue(rule.onAllNodes(hasText("Scales")).fetchSemanticsNodes().isEmpty())
    }

    fun loadSaveEditDelete(rule: ComposeContentTestRule) {
        show(rule, "add-load-form") {
            var fields by remember { mutableStateOf(ManualLoadFields(date = "2026-10-20")) }
            var saved by remember { mutableStateOf<Load?>(null) }
            var confirm by remember { mutableStateOf(false) }
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
            ) {
                AddLoadManualForm(
                    fields = fields,
                    onTripId = { fields = fields.copy(tripId = it) },
                    onDate = { fields = fields.copy(date = it) },
                    onRate = { fields = fields.copy(rate = it) },
                    onMiles = { fields = fields.copy(miles = it) },
                    onPointChange = { index, value ->
                        fields = when (index) {
                            0 -> fields.copy(pointA = value)
                            1 -> fields.copy(pointB = value)
                            else -> fields
                        }
                    },
                    onAddPoint = {},
                    onRemovePoint = {},
                    onSubmit = {},
                    rpmThresholds = RpmThresholds(minProfit = 2.0, targetProfit = 2.5),
                )
                TextButtonSave(str(R.string.add_load_save_load)) {
                    if (fields.canSave()) {
                        saved = sampleLoad(fields)
                    }
                }
                saved?.let { load ->
                    LoadCard(load = load, onClick = {}, rpmThresholds = RpmThresholds(2.0, 2.5))
                    if (!confirm) {
                        TextButtonSave(str(R.string.common_delete)) { confirm = true }
                    }
                }
            }
            if (confirm) {
                ConfirmDeleteDialog(
                    title = str(R.string.common_delete),
                    message = "Delete this load?",
                    onConfirm = {
                        saved = null
                        confirm = false
                    },
                    onDismiss = { confirm = false },
                )
            }
        }
        rule.onNode(hasSetTextAction() and hasText(str(R.string.edit_load_total_rate), substring = true))
            .performTextReplacement("2500")
        rule.onNode(hasSetTextAction() and hasText(str(R.string.add_load_point_n, "A"), substring = true))
            .performTextReplacement("Garner, NC")
        rule.tap(str(R.string.add_load_save_load))
        assertTrue(rule.onAllNodes(hasText("#T-100", substring = true)).fetchSemanticsNodes().isNotEmpty())
        rule.onNode(hasSetTextAction() and hasText(str(R.string.edit_load_total_rate), substring = true))
            .performTextReplacement("1800")
        rule.tap(str(R.string.add_load_save_load))
        assertTrue(rule.onAllNodes(hasText("#T-100", substring = true)).fetchSemanticsNodes().isNotEmpty())
        rule.tap(str(R.string.common_delete))
        rule.tap(str(R.string.common_cancel))
        assertTrue(rule.onAllNodes(hasText("#T-100", substring = true)).fetchSemanticsNodes().isNotEmpty())
        rule.tap(str(R.string.common_delete))
        rule.tap(str(R.string.common_delete))
        assertTrue(rule.onAllNodes(hasText("#T-100", substring = true)).fetchSemanticsNodes().isEmpty())
    }

    fun dieselAndPaycheckRows(rule: ComposeContentTestRule) {
        var dieselGone = false
        var paycheckGone = false
        show(rule, "diesel-paycheck") {
            var diesel by remember { mutableStateOf<Diesel?>(sampleDiesel()) }
            var paycheck by remember { mutableStateOf<Paycheck?>(samplePaycheck()) }
            var which by remember { mutableStateOf<String?>(null) }
            Column(Modifier.padding(16.dp)) {
                diesel?.let {
                    DieselFillCard(diesel = it, onClick = { which = "diesel" })
                }
                paycheck?.let {
                    PaycheckCard(row = PaycheckRow(it, null), onClick = { which = "paycheck" })
                }
            }
            when (which) {
                "diesel" -> ConfirmDeleteDialog(
                    title = str(R.string.common_delete),
                    message = "Pilot Garner",
                    onConfirm = {
                        diesel = null
                        which = null
                        dieselGone = true
                    },
                    onDismiss = { which = null },
                )

                "paycheck" -> ConfirmDeleteDialog(
                    title = str(R.string.common_delete),
                    message = "Alex",
                    onConfirm = {
                        paycheck = null
                        which = null
                        paycheckGone = true
                    },
                    onDismiss = { which = null },
                )
            }
        }
        rule.tap("Pilot Garner")
        rule.tap(str(R.string.common_cancel))
        rule.onNodeWithText("Pilot Garner", substring = true).assertIsDisplayed()
        rule.tap("Pilot Garner")
        rule.tap(str(R.string.common_delete))
        assertTrue(dieselGone)
        // The redesigned card shows the week, company and net, not the driver, so tap by net amount.
        rule.tap(MoneyFormat.formatCurrency(samplePaycheck().netAmount, decimals = 2))
        rule.tap(str(R.string.common_delete))
        assertTrue(paycheckGone)
        assertNull(null)
    }

    fun mapLoading(rule: ComposeContentTestRule) {
        var back = false
        var add = false
        show(rule, "map-loading") {
            SoftAppPageScaffold(
                title = str(R.string.map_title),
                useDashboardHero = true,
                showBack = true,
                onBack = { back = true },
                showPhoneMenu = false,
            ) {
                Column(Modifier.padding(16.dp)) {
                    TextButtonSave(str(R.string.home_add_load_button)) { add = true }
                    MapSkeleton(Modifier.height(240.dp))
                }
            }
        }
        rule.tap(str(R.string.home_add_load_button))
        assertTrue(add)
        rule.tapDescription(str(R.string.common_back))
        assertTrue(back)
    }

    private data class SettingsRow(
        val id: String,
        val title: Int,
        val subtitle: Int,
        val icon: androidx.compose.ui.graphics.vector.ImageVector,
    )

    private val settingsRows = listOf(
        SettingsRow("backup", R.string.settings_row_backup, R.string.settings_row_backup_subtitle, AppIcons.Backup),
        SettingsRow("csv", R.string.export_csv, R.string.settings_row_csv_subtitle, AppIcons.TableChart),
        SettingsRow("language", R.string.settings_language_title, R.string.settings_language_desc, AppIcons.Flag),
        SettingsRow("units", R.string.settings_units_title, R.string.settings_units_desc, AppIcons.Route),
        SettingsRow("week", R.string.settings_week_start_title, R.string.settings_row_week_subtitle, AppIcons.CalendarMonth),
        SettingsRow("rpm", R.string.settings_rpm_thresholds_title, R.string.settings_rpm_thresholds_title, AppIcons.Gauge),
        SettingsRow("telegram", R.string.settings_row_telegram, R.string.settings_row_telegram, AppIcons.Send),
        SettingsRow("quiet", R.string.settings_quiet_hours_title, R.string.settings_quiet_hours_desc, AppIcons.Schedule),
        SettingsRow("privacy", R.string.settings_row_privacy, R.string.settings_row_privacy_subtitle, AppIcons.PrivacyTip),
        SettingsRow("delete", R.string.settings_delete_account_title, R.string.settings_delete_subtitle, AppIcons.DeleteForever),
    )

    @Composable
    private fun TextButtonSave(label: String, onClick: () -> Unit) {
        TextButton(onClick = onClick) { Text(label) }
    }

    private fun sampleLoad(fields: ManualLoadFields) = Load(
        id = "load-1",
        tripId = fields.tripId.ifBlank { "T-100" },
        date = fields.date.ifBlank { "2026-10-20" },
        totalRate = Money.fromDollars(fields.parsedRate() ?: 0.0),
        totalMiles = fields.parsedMiles(),
        pointA = fields.pointA,
        pointB = fields.pointB.ifBlank { "Dallas, TX" },
        puCount = 1,
        delCount = 1,
        weekNumber = 43,
        year = 2026,
        rawMessage = "",
        parsedAt = 1L,
        updatedAt = 1L,
    )

    private fun sampleDiesel() = Diesel(
        id = 1,
        weekNumber = 43,
        year = 2026,
        weekLabel = "Oct 19–25",
        weekStartDate = "2026-10-19",
        weekEndDate = "2026-10-25",
        totalAmount = Money.fromDollars(180.0),
        gallons = 40.0,
        pricePerGallon = UnitPrice.fromDollars(4.5),
        location = "Pilot Garner",
        rawExtractedText = "",
        sourceFileName = null,
        addedAt = 1L,
    )

    private fun samplePaycheck() = Paycheck(
        id = 1,
        weekNumber = 43,
        year = 2026,
        weekLabel = "Oct 19–25",
        weekStartDate = "2026-10-19",
        weekEndDate = "2026-10-25",
        driverName = "Alex",
        grossAmount = Money.fromDollars(2500.0),
        netAmount = Money.fromDollars(1800.0),
        rawExtractedText = "",
        sourceFileName = null,
        addedAt = 1L,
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
