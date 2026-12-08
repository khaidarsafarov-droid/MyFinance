package com.truckerload.widget.glance

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceTheme
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.glance.material3.ColorProviders
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.truckerload.data.local.DatabaseStartup
import com.truckerload.presentation.MainActivity
import com.truckerload.utils.AppLocale
import com.truckerload.widget.WidgetCabinColors
import com.truckerload.widget.WidgetDataStore
import com.truckerload.widget.WidgetDayProjection
import com.truckerload.widget.WidgetDaySelectionStore
import com.truckerload.widget.WidgetPrefs
import com.truckerload.widget.WidgetPrefsStore
import com.truckerload.widget.WidgetStats

internal val CabinSize2x2 = DpSize(170.dp, 170.dp)
internal val CabinSize4x2 = DpSize(360.dp, 190.dp)
internal val CabinSize4x3 = DpSize(360.dp, 300.dp)
internal val CabinSize4x4 = DpSize(360.dp, 360.dp)

/** Canonical cells only. Extra sizes multiplied the pre-31 Binder payload. */
internal val CabinResponsiveSizes = setOf(
    CabinSize2x2,
    CabinSize4x2,
    CabinSize4x3,
)

private val cabinSizeMode: SizeMode
    get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        SizeMode.Exact
    } else {
        SizeMode.Responsive(CabinResponsiveSizes)
    }

internal val WidgetGlanceRevisionKey = longPreferencesKey("widget_rev")

object OneUiGlanceWidgets {
    suspend fun updateAll(context: Context) {
        val app = context.applicationContext
        bumpRevision(app, OneUiSquareGlanceWidget())
        bumpRevision(app, OneUiWideGlanceWidget())
        OneUiSquareGlanceWidget().updateAll(app)
        OneUiWideGlanceWidget().updateAll(app)
        // No extra ACTION_APPWIDGET_UPDATE broadcast: updateAll already pushes the new
        // RemoteViews, and the broadcast made every widget render twice.
    }

    private suspend fun bumpRevision(context: Context, widget: GlanceAppWidget) {
        val manager = GlanceAppWidgetManager(context)
        val ids = runCatching { manager.getGlanceIds(widget.javaClass) }.getOrDefault(emptyList())
        ids.forEach { glanceId ->
            runCatching {
                updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                    prefs.toMutablePreferences().apply {
                        this[WidgetGlanceRevisionKey] = System.currentTimeMillis()
                    }
                }
            }
        }
    }
}

internal class OneUiSquareGlanceWidget : GlanceAppWidget() {
    /** Exact on API 31+ so shrinking to 2 rows switches layout; Responsive on older APIs. */
    override val sizeMode: SizeMode get() = cabinSizeMode
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideCabinGlance(context, id)
    }
}

internal class OneUiWideGlanceWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode get() = cabinSizeMode
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideCabinGlance(context, id)
    }
}

class OneUiSquareGlanceReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = OneUiSquareGlanceWidget()
}

class OneUiWideGlanceReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = OneUiWideGlanceWidget()
}

private suspend fun GlanceAppWidget.provideCabinGlance(context: Context, id: GlanceId) {
    val localized = AppLocale.wrap(context)
    DatabaseStartup.awaitReadyOrFalse()
    runCatching {
        getAppWidgetState(localized, PreferencesGlanceStateDefinition, id)[WidgetGlanceRevisionKey]
    }
    val week = WidgetDataStore.load(localized)
    val stored = WidgetDaySelectionStore.load(localized, id)
    val todayOffset = WidgetDayProjection.todayOffset()
    val selected = WidgetDayProjection.clampSelection(stored, todayOffset)
    val shown = WidgetDayProjection.project(week, stored, todayOffset)
    val appWidgetId = runCatching {
        GlanceAppWidgetManager(localized).getAppWidgetId(id)
    }.getOrDefault(AppWidgetManager.INVALID_APPWIDGET_ID)
    val prefs = if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
        WidgetPrefsStore.load(localized, appWidgetId)
    } else {
        WidgetPrefs()
    }
    val (scheme, colors) = WidgetCabinColors.resolve(localized, prefs.themeMode)
    provideContent {
        CompositionLocalProvider(
            LocalCabinColors provides colors,
            LocalWidgetSizeMode provides prefs.sizeMode,
        ) {
            CabinGlanceTheme(scheme) {
                CabinBudgetBySize(
                    context = localized,
                    shown = shown,
                    week = week,
                    selectedOffset = selected,
                    showGross = prefs.showGross,
                    showPace = prefs.showPace,
                    showGoal = prefs.showGoal,
                )
            }
        }
    }
}

/** One HUD for both providers; [HudBody] reads the exact cell size and decides what fits. */
@Composable
private fun CabinBudgetBySize(
    context: Context,
    shown: WidgetStats,
    week: WidgetStats,
    selectedOffset: Int,
    showGross: Boolean,
    showPace: Boolean,
    showGoal: Boolean,
) {
    HudBody(
        context = context,
        shown = shown,
        week = week,
        selectedOffset = selectedOffset,
        showGross = showGross,
        showPace = showPace,
        showGoal = showGoal,
    )
}

@Composable
private fun CabinGlanceTheme(scheme: ColorScheme, content: @Composable () -> Unit) {
    GlanceTheme(
        colors = ColorProviders(
            light = scheme,
            dark = scheme,
        ),
        content = content,
    )
}

internal fun routeIntent(context: Context, route: String): Intent = Intent(context, MainActivity::class.java).apply {
    putExtra(MainActivity.EXTRA_ROUTE, route)
    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
}
