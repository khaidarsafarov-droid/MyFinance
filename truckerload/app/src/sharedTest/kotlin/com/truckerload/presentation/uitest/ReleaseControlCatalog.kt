package com.truckerload.presentation.uitest

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.truckerload.R
import com.truckerload.data.preferences.AuthStore
import com.truckerload.data.preferences.UserProfileStore
import com.truckerload.domain.goal.PaceStatus
import com.truckerload.domain.goal.WeeklyGoalProgress
import com.truckerload.domain.money.Money
import com.truckerload.domain.premium.PremiumOfferQuote
import com.truckerload.domain.premium.PremiumPlan
import com.truckerload.domain.premium.PremiumPlanQuote
import com.truckerload.domain.premium.PremiumPolicy
import com.truckerload.domain.units.DistanceUnit
import com.truckerload.presentation.ScreenPhase
import com.truckerload.presentation.components.AppDrawerContent
import com.truckerload.presentation.components.CameraPermissionDeniedPanel
import com.truckerload.presentation.components.DrawerDestination
import com.truckerload.presentation.components.QuickActionsBottomSheet
import com.truckerload.presentation.premium.PaywallScreen
import com.truckerload.presentation.screens.about.AboutAppScreen
import com.truckerload.presentation.screens.add.AddLoadInputMode
import com.truckerload.presentation.screens.add.AddLoadModeSelector
import com.truckerload.presentation.screens.auth.FirstRunNameScreen
import com.truckerload.presentation.screens.auth.FirstRunViewModel
import com.truckerload.presentation.screens.auth.TelegramOnboardingContent
import com.truckerload.presentation.screens.auth.TelegramOnboardingStep
import com.truckerload.presentation.screens.feedback.ImprovementFeedbackScreen
import com.truckerload.presentation.screens.gallery.GalleryFilter
import com.truckerload.presentation.screens.gallery.GalleryKind
import com.truckerload.presentation.screens.gallery.GalleryScreenContent
import com.truckerload.presentation.screens.goal.GoalPremiumUi
import com.truckerload.presentation.screens.goal.GoalWeekPaging
import com.truckerload.presentation.screens.goal.WeeklyGoalContent
import com.truckerload.presentation.screens.privacy.PrivacySettingsScreen
import com.truckerload.presentation.screens.settings.DistanceUnitContent
import com.truckerload.presentation.screens.settings.LanguageSelectionContent
import com.truckerload.presentation.startup.DatabaseStartupFailed
import com.truckerload.presentation.startup.DatabaseStartupLoading
import com.truckerload.presentation.theme.TruckerLoadTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import java.io.File
import java.io.FileOutputStream

/**
 * Light Midnight & Gold screens, tapped without Play Billing, a camera, or GPS.
 * Prices on the paywall are the store quote ($4.99 / $49.99, 14-day trial).
 */
object ReleaseControlCatalog {
    fun about(rule: ComposeContentTestRule) {
        var back = false
        var improve = false
        show(rule, "about") {
            AboutAppScreen(onBack = { back = true }, onWriteImprove = { improve = true })
        }
        rule.tap(str(R.string.improve_title))
        assertTrue(improve)
        rule.tap(str(R.string.common_back))
        assertTrue(back)
    }

    fun databaseStartupLoading(rule: ComposeContentTestRule) {
        show(rule, "database-startup-loading") { DatabaseStartupLoading() }
        rule.onNodeWithText(str(R.string.db_startup_loading)).assertIsDisplayed()
    }

    fun databaseStartup(rule: ComposeContentTestRule) {
        var retry = false
        var recover = false
        show(rule, "database-startup-failed") {
            DatabaseStartupFailed(
                recoverable = true,
                onRetry = { retry = true },
                onRecover = { recover = true },
            )
        }
        rule.onNodeWithText(str(R.string.db_startup_failed_title)).assertIsDisplayed()
        rule.tap(str(R.string.db_startup_retry))
        rule.tap(str(R.string.db_startup_recover))
        // GB-137 area 3 #4: Recover asks first; the dialog's confirm button runs it.
        assertFalse(recover)
        rule.onNodeWithText(str(R.string.db_startup_recover_confirm_body)).assertIsDisplayed()
        rule.onAllNodes(hasText(str(R.string.db_startup_recover)) and hasClickAction()).onLast().performClick()
        assertTrue(retry)
        assertTrue(recover)
    }

    fun paywall(rule: ComposeContentTestRule) {
        var back = false
        show(rule, "paywall") {
            PaywallScreen(onBack = { back = true }, previewQuote = storeQuote())
        }
        rule.onNodeWithText("$4.99/month").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("$49.99/year").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(str(R.string.premium_plan_yearly)).performScrollTo().performClick()
        rule.onNodeWithText(str(R.string.premium_plan_monthly)).performScrollTo().performClick()
        rule.tap(str(R.string.premium_restore))
        rule.tap(appContext().getString(R.string.paywall_cta_trial, 14))
        assertTrue(rule.onAllNodes(hasText(str(R.string.premium_title))).fetchSemanticsNodes().isNotEmpty())
        rule.tap(str(R.string.common_back))
        assertTrue(back)
    }

    fun addLoadModes(rule: ComposeContentTestRule) {
        var mode = AddLoadInputMode.MANUAL
        show(rule, "add-load-modes") {
            var selected by remember { mutableStateOf(AddLoadInputMode.MANUAL) }
            AddLoadModeSelector(selected = selected, onSelect = {
                selected = it
                mode = it
            })
        }
        rule.tap(str(R.string.add_load_mode_paste))
        assertEquals(AddLoadInputMode.PASTE, mode)
        rule.tap(str(R.string.add_load_mode_document))
        assertEquals(AddLoadInputMode.DOCUMENT, mode)
        rule.tap(str(R.string.add_load_mode_manual))
        assertEquals(AddLoadInputMode.MANUAL, mode)
    }

    fun drawer(rule: ComposeContentTestRule) {
        val opened = mutableSetOf<DrawerDestination>()
        show(rule, "drawer") {
            Box(Modifier.fillMaxSize()) {
                AppDrawerContent(onNavigate = { opened += it }, onClose = {})
            }
        }
        drawerLabels.forEach { (destination, label) ->
            rule.tap(str(label))
            assertTrue("Drawer item $destination did nothing", destination in opened)
        }
        assertEquals(DrawerDestination.entries.toSet(), opened)
    }

    fun quickActions(rule: ComposeContentTestRule) {
        val hits = mutableListOf<String>()
        show(rule, "quick-actions") {
            QuickActionsBottomSheet(
                onDismiss = {},
                onAddLoad = { hits += "load" },
                onCamera = { hits += "camera" },
                onScan = { hits += "scan" },
                onAddDiesel = { hits += "diesel" },
            )
        }
        rule.tap(str(R.string.home_add_load_button))
        rule.tap(str(R.string.widget_camera))
        rule.tap(str(R.string.widget_scanner))
        rule.tap(str(R.string.quick_actions_diesel))
        assertEquals(listOf("load", "camera", "scan", "diesel"), hits)
    }

    fun distanceUnits(rule: ComposeContentTestRule) {
        var selected = DistanceUnit.MILES
        var back = false
        show(rule, "distance-units") {
            var current by remember { mutableStateOf(DistanceUnit.MILES) }
            DistanceUnitContent(
                selected = current,
                onSelect = {
                    current = it
                    selected = it
                },
                onBack = { back = true },
                showBack = true,
            )
        }
        rule.tap(str(R.string.settings_units_kilometers))
        assertEquals(DistanceUnit.KILOMETERS, selected)
        rule.tap(str(R.string.settings_units_miles))
        assertEquals(DistanceUnit.MILES, selected)
        rule.tap(str(R.string.common_back))
        assertTrue(back)
    }

    fun language(rule: ComposeContentTestRule) {
        var code = "en"
        var back = false
        show(rule, "language") {
            LanguageSelectionContent(
                selectedCode = "en",
                onSelect = { code = it.code },
                onBack = { back = true },
                showBack = true,
            )
        }
        rule.tapText("Русский")
        assertEquals("ru", code)
        rule.tapText("Español")
        assertEquals("es", code)
        rule.tapText("Français")
        assertEquals("fr", code)
        rule.tapText("English")
        assertEquals("en", code)
        rule.tap(str(R.string.common_back))
        assertTrue(back)
    }

    fun telegramToken(rule: ComposeContentTestRule) {
        var later = false
        show(rule, "telegram-token") {
            TelegramOnboardingContent(
                step = TelegramOnboardingStep.TOKEN,
                onPremiumLater = {},
                onTokenSaved = {},
                onLater = { later = true },
                onDone = {},
            )
        }
        rule.tap(str(R.string.telegram_onboarding_later))
        assertTrue(later)
    }

    fun telegramPaired(rule: ComposeContentTestRule) {
        var done = false
        show(rule, "telegram-paired") {
            TelegramOnboardingContent(
                step = TelegramOnboardingStep.PAIR,
                onPremiumLater = {},
                onTokenSaved = {},
                onLater = {},
                onDone = { done = true },
                pairedChatId = 42L,
            )
        }
        rule.tap(str(R.string.telegram_onboarding_done))
        assertTrue(done)
    }

    fun firstRunSkip(rule: ComposeContentTestRule) {
        val auth = AuthStore(appContext())
        auth.logout()
        val viewModel = FirstRunViewModel(auth, UserProfileStore(appContext()), appContext())
        show(rule, "first-run") {
            FirstRunNameScreen(viewModel)
        }
        rule.onNode(hasText(str(R.string.common_save)) and hasClickAction()).assertIsNotEnabled()
        rule.tap(str(R.string.first_run_skip))
        rule.waitUntil(8_000) { auth.isLoggedIn.value }
        assertTrue(auth.isLoggedIn.value)
    }

    fun firstRunSave(rule: ComposeContentTestRule) {
        val auth = AuthStore(appContext())
        auth.logout()
        val profile = UserProfileStore(appContext())
        val viewModel = FirstRunViewModel(auth, profile, appContext())
        show(rule, "first-run-named") {
            FirstRunNameScreen(viewModel)
        }
        rule.onNode(hasSetTextAction() and hasText(str(R.string.analytics_share_given_name), substring = true))
            .performTextInput("Alex")
        rule.tap(str(R.string.common_save))
        rule.waitUntil(8_000) { auth.isLoggedIn.value }
        assertEquals("Alex", profile.profile.value?.givenName)
    }

    fun improveFeedback(rule: ComposeContentTestRule) {
        var back = false
        show(rule, "improve") { ImprovementFeedbackScreen(onBack = { back = true }) }
        rule.tap(str(R.string.improve_topic_add))
        rule.tap(str(R.string.improve_topic_broken))
        rule.tap(str(R.string.improve_topic_works))
        rule.tap(str(R.string.improve_send))
        rule.onNodeWithText(str(R.string.improve_title)).assertIsDisplayed()
        rule.onNode(hasSetTextAction()).performTextInput("The week filter should remember last week.")
        rule.onNode(hasText("The week filter should remember last week.", substring = true)).assertIsDisplayed()
        rule.tap(str(R.string.common_back))
        assertTrue(back)
    }

    fun privacy(rule: ComposeContentTestRule) {
        var back = false
        show(rule, "privacy") { PrivacySettingsScreen(onBack = { back = true }) }
        rule.onNode(hasText(str(R.string.paywall_privacy_link)) and hasClickAction())
            .performScrollTo()
            .assertIsDisplayed()
        rule.tap(str(R.string.common_back))
        assertTrue(back)
    }

    fun cameraPermission(rule: ComposeContentTestRule) {
        var continued = false
        val file = File(appContext().cacheDir, "catalog-camera.jpg")
        val jpeg = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888)
        jpeg.eraseColor(android.graphics.Color.DKGRAY)
        FileOutputStream(file).use { jpeg.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        jpeg.recycle()
        assertTrue(file.length() > 0L)
        show(rule, "camera-permission") {
            CameraPermissionDeniedPanel(onContinueWithoutPhoto = { continued = true })
        }
        rule.onNode(hasText(str(R.string.camera_open_settings)) and hasClickAction()).assertIsDisplayed()
        rule.tap(str(R.string.camera_continue_without_photo))
        assertTrue(continued)
    }

    fun gallery(rule: ComposeContentTestRule) {
        var tab = GalleryKind.PHOTOS
        var captured = false
        var back = false
        show(rule, "gallery") {
            var current by remember { mutableStateOf(GalleryKind.PHOTOS) }
            GalleryScreenContent(
                tab = current,
                filter = GalleryFilter.ALL,
                query = "",
                cards = emptyList(),
                phase = ScreenPhase.Empty,
                filteredEmpty = false,
                onBack = { back = true },
                onTab = {
                    current = it
                    tab = it
                },
                onFilter = {},
                onQuery = {},
                onRetry = {},
                onOpenLoad = {},
                onCapture = { captured = true },
            )
        }
        rule.tap(str(R.string.gallery_tab_scans))
        assertEquals(GalleryKind.SCANS, tab)
        rule.tap(str(R.string.gallery_tab_photos))
        assertEquals(GalleryKind.PHOTOS, tab)
        rule.tap(str(R.string.empty_take_photo))
        assertTrue(captured)
        rule.tap(str(R.string.common_back))
        assertTrue(back)
    }

    fun weeklyGoal(rule: ComposeContentTestRule) {
        var started = false
        var saved = false
        var cancelled = false
        var previous = false
        var paywall = false
        show(rule, "weekly-goal") {
            var editing by remember { mutableStateOf(false) }
            var input by remember { mutableStateOf("") }
            WeeklyGoalContent(
                progress = emptyGoal(),
                dayPlan = null,
                motionSettled = true,
                isEditingGoal = editing,
                goalInput = input,
                goalError = null,
                isSavingGoal = false,
                suggestedGoals = emptyList(),
                onStartEdit = {
                    started = true
                    editing = true
                },
                onGoalInputChange = { input = it },
                onSaveGoal = {
                    saved = true
                    editing = false
                },
                onCancelEdit = {
                    cancelled = true
                    editing = false
                },
                onSuggestedGoal = {},
                premium = GoalPremiumUi(unlocked = false, onOpen = { paywall = true }),
                paging = GoalWeekPaging(onPreviousWeek = { previous = true }),
            )
        }
        rule.onNodeWithContentDescription(str(R.string.a11y_previous_week)).performClick()
        assertTrue(previous)
        rule.onNodeWithText(str(R.string.goal_screen_title)).assertIsDisplayed()
        rule.tap(str(R.string.goal_custom_amount))
        assertTrue(started)
        rule.onNode(hasSetTextAction()).performTextInput("2500")
        rule.tap(str(R.string.common_save))
        assertTrue(saved)
        rule.tap(str(R.string.goal_custom_amount))
        rule.tap(str(R.string.common_cancel))
        assertTrue(cancelled)
        rule.tap(str(R.string.goal_premium_teaser_action))
        assertTrue(paywall)
    }

    fun saveShot(rule: ComposeContentTestRule, name: String) {
        saveLightShot(rule, name)
    }

    private val drawerLabels = listOf(
        DrawerDestination.PAYCHECK to R.string.paycheck_title,
        DrawerDestination.DIESEL to R.string.diesel_title,
        DrawerDestination.MISC_EXPENSES to R.string.misc_expense_title,
        DrawerDestination.REPORTS to R.string.drawer_reports,
        DrawerDestination.TAX_TRACKER to R.string.tax_title,
        DrawerDestination.MAP to R.string.drawer_map,
        DrawerDestination.CAMERA to R.string.camera,
        DrawerDestination.SCANNER to R.string.scanner,
        DrawerDestination.MAINTENANCE to R.string.maintenance_title,
        DrawerDestination.SETTINGS to R.string.nav_settings,
        DrawerDestination.DOCUMENTS to R.string.drawer_documents,
        DrawerDestination.IMPROVE to R.string.drawer_improve,
        DrawerDestination.ABOUT to R.string.drawer_about,
    )

    private fun show(rule: ComposeContentTestRule, shot: String, content: @Composable () -> Unit) {
        rule.setContent {
            TruckerLoadTheme(darkTheme = false, dynamicColor = false, reduceMotion = true) {
                content()
            }
        }
        rule.waitForIdle()
        saveLightShot(rule, shot)
    }

    private fun ComposeContentTestRule.tap(label: String) {
        tapText(label, substring = false)
    }

    private fun ComposeContentTestRule.tapText(label: String, substring: Boolean = true) {
        val text = hasText(label, substring = substring)
        val clickableText = text and hasClickAction()
        val description = hasContentDescription(label)
        waitUntil(8_000) {
            onAllNodes(clickableText).fetchSemanticsNodes().isNotEmpty() ||
                onAllNodes(text).fetchSemanticsNodes().isNotEmpty() ||
                onAllNodes(description).fetchSemanticsNodes().isNotEmpty()
        }
        val nodes = when {
            onAllNodes(clickableText).fetchSemanticsNodes().isNotEmpty() -> onAllNodes(clickableText)
            onAllNodes(text).fetchSemanticsNodes().isNotEmpty() -> onAllNodes(text)
            else -> onAllNodes(description)
        }
        runCatching { nodes.onFirst().performScrollTo() }
        nodes.onFirst().performClick()
    }

    private fun saveLightShot(rule: ComposeContentTestRule, name: String) {
        // Screenshots are written on the JVM only. The emulator process cannot
        // create build/reports, and a failed write must not fail the test.
        if (!File("src/main/AndroidManifest.xml").isFile) return
        val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
        writePng(bitmap, File("build/reports/qa-screens"), name)
        writePng(bitmap, File("../docs/qa/screens"), name)
    }

    private fun writePng(bitmap: Bitmap, dir: File, name: String) {
        dir.mkdirs()
        FileOutputStream(File(dir, "$name.png")).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }

    private fun storeQuote(): PremiumOfferQuote {
        val monthly = PremiumPlanQuote(
            PremiumPlan.MONTHLY,
            "$4.99",
            PremiumPolicy.US_MONTHLY_PRICE_MICROS,
            "P14D",
            "USD",
        )
        val yearly = PremiumPlanQuote(
            PremiumPlan.YEARLY,
            "$49.99",
            PremiumPolicy.US_YEARLY_PRICE_MICROS,
            "P14D",
            "USD",
        )
        return PremiumOfferQuote("$4.99", includesFreeMonth = false, plans = listOf(monthly, yearly))
    }

    private fun emptyGoal() = WeeklyGoalProgress(
        targetAmount = Money.ZERO,
        currentGross = Money.ZERO,
        progressPercent = 0f,
        remainingAmount = Money.ZERO,
        daysActiveCalendar = 1,
        daysRemainingInWeek = 6,
        totalActiveDays = 0.0,
        actualDailyYield = Money.ZERO,
        dailyTargetNeeded = Money.ZERO,
        expectedGrossByNow = Money.ZERO,
        paceStatus = PaceStatus.ON_TRACK,
        weekLabel = "Oct 19–25",
        weekNumber = 43,
        year = 2026,
    )

    private fun appContext(): Context = ApplicationProvider.getApplicationContext()

    private fun str(id: Int): String = appContext().getString(id)
}
