package com.truckerload.presentation.navigation

import android.net.Uri
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.remember
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.truckerload.presentation.screens.add.AddPaycheckViewModel
import com.truckerload.presentation.screens.add.AddDieselScreen
import com.truckerload.presentation.screens.add.AddLoadScreen
import com.truckerload.presentation.screens.add.AddPaycheckScreen
import com.truckerload.presentation.screens.detail.LoadDetailScreen
import com.truckerload.presentation.screens.diesel.DieselJournalScreen
import com.truckerload.presentation.screens.edit.EditLoadScreen
import com.truckerload.presentation.screens.expenses.MiscExpenseScreen
import com.truckerload.presentation.screens.home.HomeViewModel
import com.truckerload.presentation.screens.paycheck.PaycheckJournalScreen
import com.truckerload.presentation.theme.ProvideLoadSharedElementScopes
import com.truckerload.presentation.theme.navAddLoadEnter
import com.truckerload.presentation.theme.navAddLoadExit
import com.truckerload.presentation.theme.navForwardEnter
import com.truckerload.presentation.theme.navForwardExit
import com.truckerload.presentation.theme.navPopEnter
import com.truckerload.presentation.theme.navPopExit
import com.truckerload.presentation.theme.navSharedElementEnter
import com.truckerload.presentation.theme.navSharedElementExit
import com.truckerload.presentation.utils.TabletDetailMaxWidth
import com.truckerload.presentation.utils.TabletReadableWidth
import com.truckerload.presentation.utils.useTwoPaneLayout

@OptIn(ExperimentalSharedTransitionApi::class)
fun NavGraphBuilder.loadsNavGraph(
    navController: NavHostController,
    reduceMotion: Boolean,
    sharedTransitionScope: SharedTransitionScope,
) {
    composable(
        route = Routes.LOAD_DETAIL,
        arguments = listOf(navArgument("loadId") { type = NavType.StringType }),
        enterTransition = { navSharedElementEnter(reduceMotion) },
        exitTransition = { navSharedElementExit(reduceMotion) },
        popEnterTransition = { navSharedElementEnter(reduceMotion) },
        popExitTransition = { navSharedElementExit(reduceMotion) },
    ) { backStackEntry ->
        val loadId = Uri.decode(backStackEntry.arguments?.getString("loadId").orEmpty())
        val homeEntry = remember(backStackEntry) {
            runCatching { navController.getBackStackEntry(Routes.HOME) }.getOrNull()
        }
        val homeViewModel: HomeViewModel? = homeEntry?.let { hiltViewModel(it) }
        ProvideLoadSharedElementScopes(
            sharedTransitionScope = sharedTransitionScope,
            animatedVisibilityScope = this,
        ) {
            TabletReadableWidth(maxWidth = TabletDetailMaxWidth) {
                LoadDetailScreen(
                    loadId = loadId,
                    onBack = { navController.popBackStack() },
                    onEdit = { navController.navigate(Routes.editLoad(loadId)) },
                    onEditMiles = { navController.navigate(Routes.editLoad(loadId, focusMiles = true)) },
                    onEditFinish = { navController.navigate(Routes.editLoad(loadId, focusFinish = true)) },
                    onDelete = {
                        homeViewModel?.revertOptimisticUpdate(loadId)
                        navController.popBackStack()
                    },
                    onPhotoClick = { navController.navigate(Routes.photoDetail(it)) },
                    onScanClick = { navController.navigate(Routes.scanDetail(it)) },
                    onCamera = { id, tripId, loadDate ->
                        navController.navigate(Routes.cameraForLoad(id, tripId, loadDate))
                    },
                    onScanner = { id, tripId, loadDate ->
                        navController.navigate(Routes.scannerForLoad(id, tripId, loadDate))
                    },
                    onOpenPrivacy = { navController.navigate(Routes.PRIVACY_SETTINGS) },
                )
            }
        }
    }
    composable(
        route = Routes.ADD_LOAD,
        enterTransition = { navAddLoadEnter(reduceMotion) },
        exitTransition = { navForwardExit(reduceMotion) },
        popEnterTransition = { navPopEnter(reduceMotion) },
        popExitTransition = { navAddLoadExit(reduceMotion) },
    ) { addLoadEntry ->
        val homeEntry = remember(addLoadEntry) {
            runCatching { navController.getBackStackEntry(Routes.HOME) }.getOrNull()
        }
        val homeViewModel: HomeViewModel? = homeEntry?.let {
            hiltViewModel(it)
        }
        ProvideLoadSharedElementScopes(
            sharedTransitionScope = sharedTransitionScope,
            animatedVisibilityScope = this,
        ) {
            TabletReadableWidth {
                AddLoadScreen(
                    onSaved = { navController.popBackStack() },
                    onBack = { navController.popBackStack() },
                    onOptimisticInsert = homeViewModel?.let { { load -> it.applyOptimisticUpdate(load) } },
                    onRevertOptimistic = homeViewModel?.let { { id -> it.revertOptimisticUpdate(id) } },
                )
            }
        }
    }
    composable(
        route = Routes.EDIT_LOAD,
        arguments = listOf(
            navArgument("loadId") { type = NavType.StringType },
            navArgument("focusFinish") {
                type = NavType.BoolType
                defaultValue = false
            },
            navArgument("focusMiles") {
                type = NavType.BoolType
                defaultValue = false
            },
        ),
        enterTransition = { navForwardEnter(reduceMotion) },
        exitTransition = { navForwardExit(reduceMotion) },
        popEnterTransition = { navPopEnter(reduceMotion) },
        popExitTransition = { navPopExit(reduceMotion) },
    ) { editBackStackEntry ->
        val loadId = Uri.decode(editBackStackEntry.arguments?.getString("loadId").orEmpty())
        val focusFinish = editBackStackEntry.arguments?.getBoolean("focusFinish") == true
        val focusMiles = editBackStackEntry.arguments?.getBoolean("focusMiles") == true
        val homeEntry = remember(editBackStackEntry) {
            runCatching { navController.getBackStackEntry(Routes.HOME) }.getOrNull()
        }
        val homeViewModel: HomeViewModel? = homeEntry?.let {
            hiltViewModel(it)
        }
        TabletReadableWidth {
            EditLoadScreen(
                loadId = loadId,
                focusFinish = focusFinish,
                focusMiles = focusMiles,
                onSaved = { navController.popBackStack() },
                onBack = { navController.popBackStack() },
                onOptimisticUpdate = homeViewModel?.let { { load -> it.applyOptimisticUpdate(load) } },
                onRevertOptimistic = homeViewModel?.let { { id -> it.revertOptimisticUpdate(id) } },
            )
        }
    }
    composable(
        route = Routes.PAYCHECK,
        enterTransition = { navForwardEnter(reduceMotion) },
        exitTransition = { navForwardExit(reduceMotion) },
        popEnterTransition = { navPopEnter(reduceMotion) },
        popExitTransition = { navPopExit(reduceMotion) },
    ) {
        PaycheckJournalScreen(
            onBack = { navController.popBackStack() },
            onAdd = { navController.navigate(Routes.ADD_PAYCHECK) { launchSingleTop = true } },
            onAddForWeek = { week, year ->
                navController.navigate(Routes.ADD_PAYCHECK) { launchSingleTop = true }
                navController.currentBackStackEntry?.savedStateHandle?.let {
                    AddPaycheckViewModel.prefillWeek(it, week, year)
                }
            },
        )
    }
    composable(
        route = Routes.ADD_PAYCHECK,
        enterTransition = { navForwardEnter(reduceMotion) },
        exitTransition = { navForwardExit(reduceMotion) },
        popEnterTransition = { navPopEnter(reduceMotion) },
        popExitTransition = { navPopExit(reduceMotion) },
    ) {
        TabletReadableWidth {
            AddPaycheckScreen(onSaved = { navController.popBackStack() }, onBack = { navController.popBackStack() })
        }
    }
    composable(
        route = Routes.DIESEL,
        enterTransition = { navForwardEnter(reduceMotion) },
        exitTransition = { navForwardExit(reduceMotion) },
        popEnterTransition = { navPopEnter(reduceMotion) },
        popExitTransition = { navPopExit(reduceMotion) },
    ) {
        if (useTwoPaneLayout()) {
            DieselListDetailHost(navController = navController)
        } else {
            DieselJournalScreen(
                onBack = { navController.popBackStack() },
                onAdd = { navController.navigate(Routes.ADD_DIESEL) { launchSingleTop = true } },
                onScan = { navController.navigate(Routes.SCANNER) },
                onEditDiesel = { id ->
                    navController.navigate(Routes.editDiesel(id)) { launchSingleTop = true }
                },
            )
        }
    }
    composable(
        route = Routes.ADD_DIESEL_WITH_ID,
        arguments = listOf(
            navArgument("dieselId") {
                type = NavType.IntType
                defaultValue = -1
            },
        ),
        enterTransition = { navForwardEnter(reduceMotion) },
        exitTransition = { navForwardExit(reduceMotion) },
        popEnterTransition = { navPopEnter(reduceMotion) },
        popExitTransition = { navPopExit(reduceMotion) },
    ) {
        TabletReadableWidth {
            AddDieselScreen(onSaved = { navController.popBackStack() }, onBack = { navController.popBackStack() })
        }
    }
    composable(
        route = Routes.MISC_EXPENSES,
        enterTransition = { navForwardEnter(reduceMotion) },
        exitTransition = { navForwardExit(reduceMotion) },
        popEnterTransition = { navPopEnter(reduceMotion) },
        popExitTransition = { navPopExit(reduceMotion) },
    ) {
        MiscExpenseScreen(onBack = { navController.popBackStack() })
    }
}
