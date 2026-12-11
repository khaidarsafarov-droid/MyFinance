package com.truckerload.widget

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards the mockup-style cabin widget: progress bar, stats row, day chips, actions.
 */
class WidgetBudgetRingActionsTest {

    @Test
    fun glanceHud_keepsRoutesActionsAndThemes() {
        val hud = readSource("widget/glance/HudContent.kt") + readSource("widget/glance/HudModel.kt")
        val layout = readSource("widget/glance/HudLayout.kt")
        val actions = readSource("widget/glance/CabinQuickAction.kt")
        val core = readSource("widget/glance/OneUiGlanceWidgets.kt")
        val chrome = readSource("widget/glance/CabinChrome.kt")
        val colors = readSource("widget/WidgetCabinColors.kt")
        val bitmaps = readSource("widget/WidgetHudBitmaps.kt")
        assertTrue(chrome.contains("cabinPlate"))
        assertTrue(chrome.contains("ColorProvider"))
        assertTrue(chrome.contains("colors.bg"))
        assertTrue(chrome.contains("cornerRadius"))
        assertTrue(core.contains("HudBody"))
        assertTrue(hud.contains("hudLayoutFor"))
        assertTrue(hud.contains("LocalSize.current"))
        assertTrue(hud.contains("LocalWidgetSizeMode.current"))
        assertTrue(hud.contains("WidgetHudBitmaps.gauge"))
        assertTrue(hud.contains("formatSplitWeekRange"))
        assertTrue(hud.contains("widget_goal_remaining"))
        assertTrue(hud.contains("widget_goal_met"))
        assertTrue(hud.contains("widget_goal_over"))
        assertTrue(hud.contains("formatUsdRpm"))
        assertTrue(hud.contains("SelectWidgetDayAction"))
        assertTrue(hud.contains("WidgetDeepLink.ROUTE_HOME"))
        assertTrue(hud.contains("WidgetDeepLink.ROUTE_STATS"))
        assertTrue(hud.contains("WidgetDeepLink.ROUTE_WEEKLY_GOAL"))
        assertTrue(hud.contains("action.launchIntent"))
        assertTrue(hud.contains("text = day.label"))
        assertTrue(!hud.contains("text = todayLabel"))
        assertTrue(layout.contains("HUD_MIN_TAP_DP = 48f"))
        assertTrue(bitmaps.contains("MAX_GAUGE_PX"))
        assertTrue(actions.indexOf("CAMERA") < actions.indexOf("SCANNER"))
        assertTrue(actions.indexOf("SCANNER") < actions.indexOf("DIESEL"))
        assertTrue(colors.contains("BrandPalettes"))
        assertTrue(colors.contains("pillBg"))
        assertTrue(!colors.contains("dynamicDarkColorScheme"))
        assertTrue(core.contains("WidgetCabinColors.resolve"))
        assertTrue(core.contains("LocalCabinColors"))
        assertTrue(!core.contains("R.string.widget_goal_out_of"))
        assertTrue(!hud.contains("widget_metric_diesel"))
        assertTrue(!hud.contains("week.dieselAmount"))
        assertTrue(!hud.contains("week.netProfit"))
        assertTrue(core.contains("CabinSize4x3"))
        assertTrue(core.contains("SizeMode.Exact"))
        assertTrue(core.contains("SizeMode.Responsive"))
        assertTrue(core.contains("LocalWidgetSizeMode"))
        assertTrue(core.contains("WidgetPrefsStore.load"))
    }

    @Test
    fun p0HomeWidget_wiresPrefsLocaleClippingAndGaugeCap() {
        val glance = readSource("widget/glance/OneUiGlanceWidgets.kt")
        assertTrue(glance.contains("AppLocale.wrap"))
        assertTrue(glance.contains("prefs.themeMode"))
        assertTrue(glance.contains("prefs.showGross"))
        val loader = readSource("widget/WidgetStatsLoader.kt")
        assertTrue(loader.contains("AppLocale.wrap"))
        val bitmaps = readSource("widget/WidgetHudBitmaps.kt")
        assertTrue(bitmaps.contains("const val MAX_GAUGE_PX = 240"))
        assertTrue(bitmaps.contains("RESPONSIVE_GAUGE_PX = 168"))
        val geometry = readSource("widget/glance/HudGeometry.kt")
        assertTrue(geometry.contains("padH * 2f - HUD_WIDTH_SAFETY_DP"))
        val buttons = readSource("widget/glance/HudContent.kt")
        assertTrue(buttons.contains("GlanceModifier.defaultWeight()"))
        assertTrue(!buttons.contains("width(hudButtonWidth"))
        val model = readSource("widget/glance/HudModel.kt")
        assertTrue(model.contains("HudGoalMath.goalMet"))
        assertTrue(model.contains("HudGoalMath.percent"))
        assertTrue(model.contains("formatSplitWeekRange"))
        assertTrue(model.contains("widgetLocale"))
        assertTrue(!model.contains("goalProgressPercent"))
        val screen = readSource("widget/WidgetConfigureScreen.kt")
        assertTrue(!screen.contains("SoftUiColors"))
        val preview = readSource("widget/WidgetConfigurePreview.kt")
        assertTrue(preview.contains("themeMode"))
        assertTrue(preview.contains("HudGaugeGeometry"))
        assertTrue(!preview.contains("100.dp"))
        assertTrue(!preview.contains("UNUSED_PARAMETER"))
    }

    @Test
    fun wideWidgetXml_defaultsToThreeRows() {
        val xml = readRes("xml/truckerload_widget_glance_4x2_info.xml")
        assertTrue(xml.contains("minHeight=\"110dp\""))
        assertTrue(xml.contains("minResizeHeight=\"110dp\""))
        assertTrue(xml.contains("targetCellHeight=\"3\""))
        assertTrue(!xml.contains("minHeight=\"180dp\""))
    }

    @Test
    fun themeSettings_repaintWidgetWhenDynamicColorChanges() {
        val src = readSource("presentation/screens/settings/ThemeSettingsSection.kt")
        val prefs = readSource("presentation/screens/settings/SettingsPreferencesViewModel.kt")
        assertTrue(src.contains("setDynamicColor"))
        assertTrue(src.contains("setThemeMode"))
        assertTrue(prefs.contains("saveDynamicColor"))
        assertTrue(prefs.contains("WidgetRefresh.refreshAndUpdateAsync"))
        assertTrue(prefs.contains("saveThemeMode"))
    }

    @Test
    fun widgetRefresh_appliesGlanceOnMainAndFlushesOnLeave() {
        val refresh = readSource("widget/WidgetRefresh.kt")
        assertTrue(refresh.contains("Dispatchers.Main.immediate"))
        assertTrue(refresh.contains("OneUiGlanceWidgets.updateAll"))
        assertTrue(refresh.contains("flushForHomeScreen"))
        assertTrue(refresh.contains("postAtFrontOfQueue"))
        assertTrue(refresh.contains("WidgetDataProvider.refresh"))
        val glance = readSource("widget/glance/OneUiGlanceWidgets.kt")
        assertTrue(glance.contains("WidgetGlanceRevisionKey"))
        // updateAll pushes RemoteViews itself; an extra broadcast rendered every widget twice.
        assertTrue(!glance.contains("sendBroadcast"))
        assertTrue(glance.contains("PreferencesGlanceStateDefinition"))
        val activity = readSource("presentation/MainActivity.kt")
        assertTrue(activity.contains("override fun onPause()"))
        assertTrue(activity.contains("WidgetRefresh.flushForHomeScreen"))
        assertTrue(activity.contains("onNewIntent"))
        val app = readSource("TruckerLoadApp.kt")
        assertTrue(app.contains("flushForHomeScreen"))
        assertTrue(app.contains("WidgetDataUpdater.updateWidgetData"))
        assertTrue(!app.contains("avoid Room+bitmap"))
        val home = readSource("presentation/screens/home/HomeViewModel.kt")
        assertTrue(!home.contains("debounce(400)"))
        val diesel = readSource("data/repository/DieselRepository.kt")
        assertTrue(diesel.contains("notifyWidgetDataChanged"))
        val paycheck = readSource("data/repository/PaycheckRepository.kt")
        assertTrue(paycheck.contains("notifyWidgetDataChanged"))
    }

    @Test
    fun cabinPlateDrawable_usesKitBackgroundToken() {
        val xml = readRes("drawable/widget_cabin_plate.xml")
        assertTrue(xml.contains("@color/widget_bg"))
        assertTrue(xml.contains("28dp"))
        assertTrue(!xml.contains("#FF12251C"))
        assertTrue(!xml.contains("#FF0B1A12"))
        assertTrue(!xml.contains("#FF07140E"))
        assertTrue(!xml.contains("#FF1E3D2E"))
        assertTrue(!xml.contains("#FF143882"))
        assertTrue(!xml.contains("#FF00E676"))
        val light = readRes("values/widget_colors.xml")
        assertTrue(light.contains("#FFFDFCFA"))
        assertTrue(light.contains("#FF3F3D9E"))
        assertTrue(light.contains("#FF16182B"))
        assertTrue(!light.contains("#FF5B54E6"))
    }

    private fun readSource(relativePath: String): String {
        val candidates = listOf(
            File("src/main/java/com/truckerload/$relativePath"),
            File("app/src/main/java/com/truckerload/$relativePath"),
            File("../app/src/main/java/com/truckerload/$relativePath"),
        )
        return candidates.firstOrNull(File::isFile)?.readText()
            ?: error("Source not found: $relativePath")
    }

    private fun readRes(relativePath: String): String {
        val candidates = listOf(
            File("src/main/res/$relativePath"),
            File("app/src/main/res/$relativePath"),
            File("../app/src/main/res/$relativePath"),
        )
        return candidates.firstOrNull(File::isFile)?.readText()
            ?: error("Resource not found: $relativePath")
    }
}
