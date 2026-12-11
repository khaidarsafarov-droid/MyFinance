package com.truckerload.presentation.uitest

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Same catalog as [ReleaseControlCatalogUiTest], on an emulator.
 * Billing, camera, and GPS stay faked: no Play purchase and no camera hardware.
 */
@RunWith(AndroidJUnit4::class)
class ReleaseControlCatalogInstrumentedTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test fun about() = ReleaseControlCatalog.about(composeRule)

    @Test fun databaseStartupLoading() = ReleaseControlCatalog.databaseStartupLoading(composeRule)

    @Test fun databaseStartup() = ReleaseControlCatalog.databaseStartup(composeRule)

    @Test fun paywall() = ReleaseControlCatalog.paywall(composeRule)

    @Test fun addLoadModes() = ReleaseControlCatalog.addLoadModes(composeRule)

    @Test fun drawer() = ReleaseControlCatalog.drawer(composeRule)

    @Test fun quickActions() = ReleaseControlCatalog.quickActions(composeRule)

    @Test fun distanceUnits() = ReleaseControlCatalog.distanceUnits(composeRule)

    @Test fun language() = ReleaseControlCatalog.language(composeRule)

    @Test fun telegramToken() = ReleaseControlCatalog.telegramToken(composeRule)

    @Test fun telegramPaired() = ReleaseControlCatalog.telegramPaired(composeRule)

    @Test fun firstRunSkip() = ReleaseControlCatalog.firstRunSkip(composeRule)

    @Test fun firstRunSave() = ReleaseControlCatalog.firstRunSave(composeRule)

    @Test fun improveFeedback() = ReleaseControlCatalog.improveFeedback(composeRule)

    @Test fun privacy() = ReleaseControlCatalog.privacy(composeRule)

    @Test fun cameraPermission() = ReleaseControlCatalog.cameraPermission(composeRule)

    @Test fun gallery() = ReleaseControlCatalog.gallery(composeRule)

    @Test fun weeklyGoal() = ReleaseControlCatalog.weeklyGoal(composeRule)

    @Test fun bottomTabs() = JournalControlCatalog.bottomTabs(composeRule)

    @Test fun settingsSheets() = JournalControlCatalog.settingsSheets(composeRule)

    @Test fun expenseJournal() = JournalControlCatalog.expenseJournal(composeRule)

    @Test fun loadSaveEditDelete() = JournalControlCatalog.loadSaveEditDelete(composeRule)

    @Test fun dieselAndPaycheckRows() = JournalControlCatalog.dieselAndPaycheckRows(composeRule)

    @Test fun mapLoading() = JournalControlCatalog.mapLoading(composeRule)

    @Test fun maintenanceTasks() = RemainingScreenCatalog.maintenanceTasks(composeRule)

    @Test fun taxSend() = RemainingScreenCatalog.taxSend(composeRule)

    @Test fun profileName() = RemainingScreenCatalog.profileName(composeRule)

    @Test fun backupRestore() = RemainingScreenCatalog.backupRestore(composeRule)

    @Test fun homeChrome() = RemainingScreenCatalog.homeChrome(composeRule)

    @Test fun settingsSwitch() = RemainingScreenCatalog.settingsSwitch(composeRule)
}
