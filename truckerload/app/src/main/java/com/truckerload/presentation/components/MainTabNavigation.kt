package com.truckerload.presentation.components

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import com.truckerload.presentation.navigation.Routes
import com.truckerload.presentation.theme.navAddLoadEnter
import com.truckerload.presentation.theme.navAddLoadExit
import com.truckerload.presentation.theme.navFadeThroughEnter
import com.truckerload.presentation.theme.navFadeThroughExit
import com.truckerload.presentation.theme.navForwardExit
import com.truckerload.presentation.theme.navModalExit
import com.truckerload.presentation.theme.navModalPopEnter
import com.truckerload.presentation.theme.navPopEnter
import com.truckerload.presentation.theme.navSharedElementEnter
import com.truckerload.presentation.theme.navSharedElementExit

enum class MainTabClickAction {
    NO_OP,
    POP_TO_TAB_ROOT,
    POP_ONCE,
    SWITCH_TAB,
}

fun shouldShowPhoneBottomBar(route: String?): Boolean {
    val current = route ?: return false
    if (isImmersivePhoneRoute(current)) return false
    return phoneTabForRoute(current) != null || isPhoneChromeToolRoute(current)
}

fun isPhoneDestinationSelected(currentRoute: String?, targetRoute: String): Boolean = phoneTabForRoute(currentRoute) == targetRoute

/**
 * Bottom-tab owner for the current destination. Nested screens (map, load
 * detail) stay on the tab they were opened from so the pill highlight
 * still shows where the user is.
 */
fun phoneTabForRoute(currentRoute: String?): String? {
    val route = currentRoute ?: return null
    if (isImmersivePhoneRoute(route)) return null
    return when {
        isHomeTabRoute(route) -> Routes.HOME
        isStatsTabRoute(route) -> Routes.STATS
        isProfileTabRoute(route) -> Routes.PROFILE
        else -> null
    }
}

/**
 * Tapping the already-selected tab pops nested screens (map → statistics)
 * instead of trapping the user until system Back.
 */
fun resolveMainTabClick(currentRoute: String?, targetTab: String, tabRootInBackStack: Boolean): MainTabClickAction {
    val currentTab = phoneTabForRoute(currentRoute)
    if (currentTab != targetTab) return MainTabClickAction.SWITCH_TAB
    if (currentRoute == targetTab) return MainTabClickAction.NO_OP
    if (tabRootInBackStack) return MainTabClickAction.POP_TO_TAB_ROOT
    return MainTabClickAction.POP_ONCE
}

fun navigateToMainRoute(route: String, navController: NavHostController) {
    val current = navController.currentDestination?.route
    val tabRootInBackStack = tabRootInBackStack(navController, route)
    when (resolveMainTabClick(current, route, tabRootInBackStack)) {
        MainTabClickAction.NO_OP -> Unit

        MainTabClickAction.POP_TO_TAB_ROOT,
        MainTabClickAction.POP_ONCE,
        -> {
            if (!navController.popBackStack(route, inclusive = false)) {
                navController.popBackStack()
            }
        }

        MainTabClickAction.SWITCH_TAB -> {
            // Profile/settings stacks: pop to tab root when it exists instead of
            // launchSingleTop leaving tool screens on top.
            if (navController.popBackStack(route, inclusive = false)) {
                return
            }
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }
}

private fun tabRootInBackStack(navController: NavHostController, route: String): Boolean =
    runCatching { navController.getBackStackEntry(route) }.isSuccess

/** Bottom destinations. Diesel is intentionally not a tab. */
internal val phoneBottomDestinations = listOf(Routes.HOME, Routes.STATS, Routes.PROFILE)

/**
 * 1 when [toRoute] sits to the right of [fromRoute] on the phone bar, -1 the
 * other way, 0 when either screen is not a bottom tab.
 */
internal fun mainTabSlideSign(fromRoute: String?, toRoute: String?): Int {
    val from = phoneBottomDestinations.indexOf(fromRoute)
    val to = phoneBottomDestinations.indexOf(toRoute)
    if (from < 0 || to < 0 || from == to) return 0
    return if (to > from) 1 else -1
}

internal fun isImmersivePhoneRoute(route: String): Boolean = route == Routes.CAMERA ||
    route.startsWith("camera_load") ||
    route == Routes.SCANNER ||
    route.startsWith("scanner_load") ||
    route.startsWith("attach_pick") ||
    route == Routes.SCAN_GALLERY ||
    route == Routes.PHOTO_GALLERY ||
    route == Routes.GALLERY ||
    route == Routes.GALLERY_LOAD ||
    route == Routes.GALLERY_VIEWER ||
    route.startsWith("photo_detail") ||
    route.startsWith("scan_detail") ||
    route == Routes.ADD_PAYCHECK ||
    route.startsWith(Routes.ADD_DIESEL) ||
    route == Routes.MISC_EXPENSES

internal fun isPhoneTopLevelRoute(route: String?): Boolean =
    route in phoneBottomDestinations || route == Routes.ANALYTICS || route == Routes.MAP

internal fun isPhoneModalRoute(route: String?): Boolean = route != null && isImmersivePhoneRoute(route)

internal fun isLoadDetailRoute(route: String?): Boolean = route == Routes.LOAD_DETAIL

internal fun isAddLoadRoute(route: String?): Boolean = route == Routes.ADD_LOAD

/** Non-immersive tool screens where phone users still need the bottom tab bar. */
internal fun isPhoneChromeToolRoute(route: String): Boolean = route == Routes.SETTINGS ||
    route == Routes.PRIVACY_SETTINGS ||
    route == Routes.LANGUAGE_SETTINGS ||
    route == Routes.ABOUT ||
    route == Routes.IMPROVE ||
    route == Routes.MAINTENANCE ||
    route == Routes.TAX_TRACKER ||
    route == Routes.DIESEL ||
    route == Routes.PAYCHECK

internal fun isHomeTabRoute(route: String): Boolean = route == Routes.HOME ||
    route.startsWith("load_detail") ||
    route.startsWith("edit_load") ||
    route == Routes.ADD_LOAD

internal fun isStatsTabRoute(route: String): Boolean = route == Routes.STATS ||
    route == Routes.ANALYTICS ||
    route == Routes.MAP

internal fun isProfileTabRoute(route: String): Boolean = route == Routes.PROFILE

/**
 * Route-aware exit/popEnter for top-level tabs so pushing a detail/settings/modal screen
 * from a tab matches the incoming screen's motion and predictive back stays synced.
 */
fun topLevelExitTransition(reduceMotion: Boolean, targetRoute: String?): ExitTransition = when {
    isPhoneTopLevelRoute(targetRoute) -> navFadeThroughExit(reduceMotion)
    isAddLoadRoute(targetRoute) -> navAddLoadExit(reduceMotion)
    isLoadDetailRoute(targetRoute) -> navSharedElementExit(reduceMotion)
    isPhoneModalRoute(targetRoute) -> navModalExit(reduceMotion)
    else -> navForwardExit(reduceMotion)
}

fun topLevelPopEnterTransition(reduceMotion: Boolean, initialRoute: String?): EnterTransition = when {
    isPhoneTopLevelRoute(initialRoute) -> navFadeThroughEnter(reduceMotion)
    isAddLoadRoute(initialRoute) -> navAddLoadEnter(reduceMotion)
    isLoadDetailRoute(initialRoute) -> navSharedElementEnter(reduceMotion)
    isPhoneModalRoute(initialRoute) -> navModalPopEnter(reduceMotion)
    else -> navPopEnter(reduceMotion)
}
