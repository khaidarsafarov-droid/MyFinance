package com.truckerload.widget

import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import com.truckerload.presentation.screens.add.DieselQuickAddActivity

object WidgetDeepLink {
    const val ROUTE_HOME = "home"

    /**
     * Opens Analytics (RPM / period stats). Value is **"analytics"** — not `"stats"` —
     * because [com.truckerload.presentation.navigation.Routes.STATS] hosts WeeklyGoalScreen.
     */
    const val ROUTE_STATS = "analytics"
    const val ROUTE_ADD_LOAD = "add_load"
    const val ROUTE_JOURNAL_THIS_WEEK = "journal_this_week"

    /** Opens WeeklyGoalScreen via [com.truckerload.presentation.navigation.Routes.STATS]. */
    const val ROUTE_WEEKLY_GOAL = "weekly_goal"
    const val ROUTE_CAMERA = "camera"
    const val ROUTE_SCANNER = "scanner"
    const val ROUTE_ADD_DIESEL = "add_diesel"
    const val ROUTE_ADD_PAYCHECK = "add_paycheck"

    /** Shared spreadsheet diesel opens the journal import, not the receipt form. */
    const val ROUTE_SHARE_DIESEL_SHEET = "share_diesel_sheet"
    const val ROUTE_SHARE_EXPENSES = "share_expenses"
    const val ROUTE_SHARE_MAINTENANCE = "share_maintenance"

    /** Opens PaywallScreen. Used by the day-7 survey notification. */
    const val ROUTE_PAYWALL = "paywall"

    /** Pick a recent load, then open camera attached to it. */
    const val ROUTE_ATTACH_CAMERA = "attach_pick/camera"

    /** Pick a recent load, then open scanner attached to it. */
    const val ROUTE_ATTACH_SCANNER = "attach_pick/scanner"
    private const val PREFS = "truckerload_widget"
    private const val KEY_OPEN_THIS_WEEK = "open_this_week"

    /**
     * Maps a widget / MainActivity EXTRA_ROUTE value to a NavGraph route string.
     * Pure helper for unit tests and to keep NavGraph branches consistent.
     *
     * Widget Camera/Scan open the load picker first so media is attached to a trip.
     */
    fun resolveNavRoute(deepLinkRoute: String): String? = shareImportRoute(deepLinkRoute) ?: when (deepLinkRoute) {
        ROUTE_HOME, "home" -> "home"

        ROUTE_ADD_LOAD, "add_load" -> "add_load"

        // Current + legacy widget RPM target (pre-rename value was "stats")
        ROUTE_STATS, "analytics", "stats" -> "analytics"

        ROUTE_JOURNAL_THIS_WEEK -> "home"

        ROUTE_WEEKLY_GOAL -> "stats"

        // WeeklyGoalScreen lives at Routes.STATS
        ROUTE_CAMERA, "camera", ROUTE_ATTACH_CAMERA -> ROUTE_ATTACH_CAMERA

        ROUTE_SCANNER, "scanner", ROUTE_ATTACH_SCANNER -> ROUTE_ATTACH_SCANNER

        ROUTE_ADD_DIESEL, "diesel", "add_diesel" -> ROUTE_ADD_DIESEL

        ROUTE_ADD_PAYCHECK, "add_paycheck" -> "add_paycheck"

        ROUTE_PAYWALL, "paywall" -> "paywall"

        else -> null
    }

    private fun shareImportRoute(route: String): String? = when (route) {
        ROUTE_SHARE_DIESEL_SHEET -> "diesel"
        ROUTE_SHARE_EXPENSES -> "misc_expenses"
        ROUTE_SHARE_MAINTENANCE -> "maintenance"
        "gallery/scans" -> "gallery/scans"
        else -> null
    }

    /**
     * Allow-list for [com.truckerload.presentation.MainActivity] extras and
     * `truckerload://app/` paths. Blank input is not a deep link. Anything else
     * that is not on the list opens home. Navigation only — callers must not
     * save, delete, or sync because of this value.
     */
    fun sanitizeIncomingRoute(raw: String?): String? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return resolveNavRoute(trimmed) ?: ROUTE_HOME
    }

    fun isJournalThisWeekToken(raw: String?): Boolean = raw?.trim() == ROUTE_JOURNAL_THIS_WEEK

    fun markOpenJournalThisWeek(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit {
                putBoolean(KEY_OPEN_THIS_WEEK, true)
            }
    }

    fun consumeOpenJournalThisWeek(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val open = prefs.getBoolean(KEY_OPEN_THIS_WEEK, false)
        if (open) {
            prefs.edit { remove(KEY_OPEN_THIS_WEEK) }
        }
        return open
    }

    /**
     * Home-screen diesel button: mid-size overlay, not the full app.
     * Explicit component so the launcher PendingIntent can start a non-exported activity.
     */
    fun dieselQuickAddIntent(context: Context): Intent = Intent(context, DieselQuickAddActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_ACTIVITY_CLEAR_TOP or
            Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
    }
}
