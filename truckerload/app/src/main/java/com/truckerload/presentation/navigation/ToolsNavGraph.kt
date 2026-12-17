package com.truckerload.presentation.navigation

import android.net.Uri
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.truckerload.domain.premium.PremiumFeature
import com.truckerload.presentation.components.mainTabSlideSign
import com.truckerload.presentation.components.topLevelExitTransition
import com.truckerload.presentation.components.topLevelPopEnterTransition
import com.truckerload.presentation.premium.PaywallScreen
import com.truckerload.presentation.premium.PremiumGate
import com.truckerload.presentation.screens.about.AboutAppScreen
import com.truckerload.presentation.screens.analytics.AnalyticsScreen
import com.truckerload.presentation.screens.attach.AttachLoadPickScreen
import com.truckerload.presentation.screens.attach.AttachPickMode
import com.truckerload.presentation.screens.camera.CameraFlowScreen
import com.truckerload.presentation.screens.feedback.ImprovementFeedbackScreen
import com.truckerload.presentation.screens.gallery.GalleryKind
import com.truckerload.presentation.screens.gallery.GalleryLoadScreen
import com.truckerload.presentation.screens.gallery.GalleryScreen
import com.truckerload.presentation.screens.gallery.GalleryViewerScreen
import com.truckerload.presentation.screens.goal.WeeklyGoalScreen
import com.truckerload.presentation.screens.maintenance.MaintenanceScreen
import com.truckerload.presentation.screens.map.MapScreen
import com.truckerload.presentation.screens.privacy.PrivacySettingsScreen
import com.truckerload.presentation.screens.scanner.ScannerFlowScreen
import com.truckerload.presentation.screens.settings.DistanceUnitScreen
import com.truckerload.presentation.screens.settings.LanguageSelectionScreen
import com.truckerload.presentation.screens.settings.SettingsScreen
import com.truckerload.presentation.screens.tax.TaxTrackerScreen
import com.truckerload.presentation.theme.ProvideLoadSharedElementScopes
import com.truckerload.presentation.theme.mainTabEnter
import com.truckerload.presentation.theme.mainTabExit
import com.truckerload.presentation.theme.navForwardEnter
import com.truckerload.presentation.theme.navForwardExit
import com.truckerload.presentation.theme.navModalEnter
import com.truckerload.presentation.theme.navModalExit
import com.truckerload.presentation.theme.navModalPopEnter
import com.truckerload.presentation.theme.navModalPopExit
import com.truckerload.presentation.theme.navPopEnter
import com.truckerload.presentation.theme.navPopExit
import com.truckerload.presentation.theme.tabEnterTransition
import com.truckerload.presentation.theme.tabExitTransition

@OptIn(ExperimentalSharedTransitionApi::class)
fun NavGraphBuilder.toolsNavGraph(
    navController: NavHostController,
    tablet: Boolean,
    reduceMotion: Boolean,
    sharedTransitionScope: SharedTransitionScope,
) {
    composable(
        route = Routes.ANALYTICS,
        enterTransition = { tabEnterTransition(reduceMotion) },
        exitTransition = { tabExitTransition(reduceMotion) },
        popEnterTransition = { tabEnterTransition(reduceMotion) },
        popExitTransition = { tabExitTransition(reduceMotion) },
    ) {
        ProvideLoadSharedElementScopes(
            sharedTransitionScope = sharedTransitionScope,
            animatedVisibilityScope = this,
        ) {
            PremiumGate(PremiumFeature.ANALYTICS, onBack = { navController.popBackStack() }, blurTeaser = true) {
                AnalyticsScreen(
                    onBack = { navController.popBackStack() },
                    onLoadClick = { loadId -> navController.navigate(Routes.loadDetail(loadId)) },
                    onAbout = { navController.navigate(Routes.ABOUT) { launchSingleTop = true } },
                    onImprove = { navController.navigate(Routes.IMPROVE) { launchSingleTop = true } },
                )
            }
        }
    }
    composable(
        route = Routes.STATS,
        enterTransition = {
            mainTabEnter(
                reduceMotion,
                mainTabSlideSign(initialState.destination.route, targetState.destination.route),
            )
        },
        exitTransition = {
            topLevelExitTransition(reduceMotion, targetState.destination.route)
        },
        popEnterTransition = {
            topLevelPopEnterTransition(reduceMotion, initialState.destination.route)
        },
        popExitTransition = {
            mainTabExit(
                reduceMotion,
                mainTabSlideSign(initialState.destination.route, targetState.destination.route),
            )
        },
    ) {
        // Defer the goal ring, focus, and celebration until this fade-through
        // has settled. They were starting on the first frame, on top of Home's exit.
        val motionSettled = reduceMotion || transition.currentState == transition.targetState
        // The goal itself is free. Pace, day plan, and after-diesel are a blurred
        // teaser that opens the contextual paywall inside the screen.
        WeeklyGoalScreen(motionSettled = motionSettled)
    }
    composable(
        route = Routes.MAP,
        enterTransition = { tabEnterTransition(reduceMotion) },
        exitTransition = { tabExitTransition(reduceMotion) },
        popEnterTransition = { tabEnterTransition(reduceMotion) },
        popExitTransition = { tabExitTransition(reduceMotion) },
    ) {
        PremiumGate(PremiumFeature.MAP, onBack = { navController.popBackStack() }, blurTeaser = true) {
            MapScreen(
                onBack = { navController.popBackStack() },
                onAddLoad = { navController.navigate(Routes.ADD_LOAD) { launchSingleTop = true } },
            )
        }
    }
    composable(
        route = Routes.MAINTENANCE,
        enterTransition = { navForwardEnter(reduceMotion) },
        exitTransition = { navForwardExit(reduceMotion) },
        popEnterTransition = { navPopEnter(reduceMotion) },
        popExitTransition = { navPopExit(reduceMotion) },
    ) {
        MaintenanceScreen(onBack = { navController.popBackStack() })
    }
    composable(
        route = Routes.TAX_TRACKER,
        enterTransition = { navForwardEnter(reduceMotion) },
        exitTransition = { navForwardExit(reduceMotion) },
        popEnterTransition = { navPopEnter(reduceMotion) },
        popExitTransition = { navPopExit(reduceMotion) },
    ) {
        PremiumGate(PremiumFeature.TAX, onBack = { navController.popBackStack() }, blurTeaser = true) {
            TaxTrackerScreen(onBack = { navController.popBackStack() })
        }
    }
    composable(
        route = Routes.SETTINGS,
        enterTransition = { navForwardEnter(reduceMotion) },
        exitTransition = { navForwardExit(reduceMotion) },
        popEnterTransition = { navPopEnter(reduceMotion) },
        popExitTransition = { navPopExit(reduceMotion) },
    ) {
        val motionSettled = reduceMotion || transition.currentState == transition.targetState
        SettingsScreen(
            onBack = { navController.popBackStack() },
            showBack = !tablet,
            onOpenPrivacy = { navController.navigate(Routes.PRIVACY_SETTINGS) },
            onOpenLanguage = { navController.navigate(Routes.LANGUAGE_SETTINGS) },
            onOpenUnits = { navController.navigate(Routes.DISTANCE_UNITS) },
            motionSettled = motionSettled,
            onOpenAbout = { navController.navigate(Routes.ABOUT) { launchSingleTop = true } },
        )
    }
    composable(
        route = Routes.LANGUAGE_SETTINGS,
        enterTransition = { navForwardEnter(reduceMotion) },
        exitTransition = { navForwardExit(reduceMotion) },
        popEnterTransition = { navPopEnter(reduceMotion) },
        popExitTransition = { navPopExit(reduceMotion) },
    ) {
        LanguageSelectionScreen(
            onBack = { navController.popBackStack() },
            showBack = !tablet,
        )
    }
    composable(
        route = Routes.DISTANCE_UNITS,
        enterTransition = { navForwardEnter(reduceMotion) },
        exitTransition = { navForwardExit(reduceMotion) },
        popEnterTransition = { navPopEnter(reduceMotion) },
        popExitTransition = { navPopExit(reduceMotion) },
    ) {
        DistanceUnitScreen(
            onBack = { navController.popBackStack() },
            showBack = !tablet,
        )
    }
    composable(
        route = Routes.PRIVACY_SETTINGS,
        enterTransition = { navForwardEnter(reduceMotion) },
        exitTransition = { navForwardExit(reduceMotion) },
        popEnterTransition = { navPopEnter(reduceMotion) },
        popExitTransition = { navPopExit(reduceMotion) },
    ) {
        PrivacySettingsScreen(
            onBack = { navController.popBackStack() },
            showBack = !tablet,
        )
    }
    composable(
        route = Routes.ABOUT,
        enterTransition = { navForwardEnter(reduceMotion) },
        exitTransition = { navForwardExit(reduceMotion) },
        popEnterTransition = { navPopEnter(reduceMotion) },
        popExitTransition = { navPopExit(reduceMotion) },
    ) {
        AboutAppScreen(
            onBack = { navController.popBackStack() },
            onWriteImprove = { navController.navigate(Routes.IMPROVE) { launchSingleTop = true } },
            onOpenRoute = { route -> navController.navigate(route) { launchSingleTop = true } },
        )
    }
    composable(
        route = Routes.IMPROVE,
        enterTransition = { navForwardEnter(reduceMotion) },
        exitTransition = { navForwardExit(reduceMotion) },
        popEnterTransition = { navPopEnter(reduceMotion) },
        popExitTransition = { navPopExit(reduceMotion) },
    ) {
        ImprovementFeedbackScreen(
            onBack = { navController.popBackStack() },
        )
    }
    composable(
        route = Routes.ATTACH_PICK,
        arguments = listOf(
            navArgument("mode") { type = NavType.StringType },
        ),
        enterTransition = { navModalEnter(reduceMotion) },
        exitTransition = { navModalExit(reduceMotion) },
        popEnterTransition = { navModalPopEnter(reduceMotion) },
        popExitTransition = { navModalPopExit(reduceMotion) },
    ) { entry ->
        val modeArg = Uri.decode(entry.arguments?.getString("mode").orEmpty())
        val mode = when (modeArg) {
            "scanner" -> AttachPickMode.SCANNER
            else -> AttachPickMode.CAMERA
        }
        // Plain photos are free; the scanner stays Premium.
        val picker: @Composable () -> Unit = {
            AttachLoadPickScreen(
                mode = mode,
                onCancel = { navController.popBackStack() },
                onAddLoad = {
                    navController.popBackStack()
                    navController.navigate(Routes.ADD_LOAD) { launchSingleTop = true }
                },
                onLoadSelected = { load ->
                    navController.popBackStack()
                    val dest = when (mode) {
                        AttachPickMode.CAMERA -> Routes.cameraForLoad(load.id, load.tripId, load.date)
                        AttachPickMode.SCANNER -> Routes.scannerForLoad(load.id, load.tripId, load.date)
                    }
                    navController.navigate(dest) { launchSingleTop = true }
                },
            )
        }
        if (mode == AttachPickMode.SCANNER) {
            PremiumGate(PremiumFeature.SCANNER, onBack = { navController.popBackStack() }) { picker() }
        } else {
            picker()
        }
    }
    composable(
        route = Routes.CAMERA,
        enterTransition = { navModalEnter(reduceMotion) },
        exitTransition = { navModalExit(reduceMotion) },
        popEnterTransition = { navModalPopEnter(reduceMotion) },
        popExitTransition = { navModalPopExit(reduceMotion) },
    ) {
        CameraFlowScreen(
            onFinished = { navController.popBackStack() },
            onOpenGallery = { navController.navigate(Routes.galleryPhotos()) },
        )
    }
    composable(
        route = Routes.CAMERA_FOR_LOAD,
        arguments = listOf(
            navArgument("loadId") { type = NavType.StringType },
            navArgument("tripId") { type = NavType.StringType },
            navArgument("loadDate") { type = NavType.StringType },
        ),
        enterTransition = { navModalEnter(reduceMotion) },
        exitTransition = { navModalExit(reduceMotion) },
        popEnterTransition = { navModalPopEnter(reduceMotion) },
        popExitTransition = { navModalPopExit(reduceMotion) },
    ) { entry ->
        val loadId = Uri.decode(entry.arguments?.getString("loadId").orEmpty())
        val tripId = Uri.decode(entry.arguments?.getString("tripId").orEmpty())
        val loadDate = Uri.decode(entry.arguments?.getString("loadDate").orEmpty())
            .takeIf { it != "_" }.orEmpty()
        CameraFlowScreen(
            onFinished = {
                if (loadId.isNotBlank() && loadId != "_") {
                    navController.popBackStack()
                    navController.navigate(Routes.loadDetail(loadId)) {
                        launchSingleTop = true
                    }
                } else {
                    navController.popBackStack()
                }
            },
            onOpenGallery = { navController.navigate(Routes.galleryPhotos()) },
            attachLoadId = loadId.takeIf { it.isNotBlank() && it != "_" },
            attachTripId = tripId.takeIf { it.isNotBlank() && it != "_" },
            attachLoadDate = loadDate,
        )
    }
    composable(
        route = Routes.SCANNER,
        enterTransition = { navModalEnter(reduceMotion) },
        exitTransition = { navModalExit(reduceMotion) },
        popEnterTransition = { navModalPopEnter(reduceMotion) },
        popExitTransition = { navModalPopExit(reduceMotion) },
    ) {
        PremiumGate(PremiumFeature.SCANNER, onBack = { navController.popBackStack() }) {
            ScannerFlowScreen(
                onFinished = { navController.popBackStack() },
                onOpenGallery = { navController.navigate(Routes.galleryScans()) },
                onCameraFallback = {
                    navController.popBackStack()
                    navController.navigate(Routes.CAMERA) { launchSingleTop = true }
                },
                onCreateEntry = { route ->
                    navController.popBackStack()
                    navController.navigate(route) { launchSingleTop = true }
                },
            )
        }
    }
    composable(
        route = Routes.SCANNER_FOR_LOAD,
        arguments = listOf(
            navArgument("loadId") { type = NavType.StringType },
            navArgument("tripId") { type = NavType.StringType },
            navArgument("loadDate") { type = NavType.StringType },
        ),
        enterTransition = { navModalEnter(reduceMotion) },
        exitTransition = { navModalExit(reduceMotion) },
        popEnterTransition = { navModalPopEnter(reduceMotion) },
        popExitTransition = { navModalPopExit(reduceMotion) },
    ) { entry ->
        val loadId = Uri.decode(entry.arguments?.getString("loadId").orEmpty())
        val tripId = Uri.decode(entry.arguments?.getString("tripId").orEmpty())
        val loadDate = Uri.decode(entry.arguments?.getString("loadDate").orEmpty())
            .takeIf { it != "_" }.orEmpty()
        PremiumGate(PremiumFeature.SCANNER, onBack = { navController.popBackStack() }) {
            ScannerFlowScreen(
                onFinished = { navController.popBackStack() },
                onOpenGallery = { navController.navigate(Routes.galleryScans()) },
                onCameraFallback = {
                    navController.popBackStack()
                    if (loadId.isNotBlank() && loadId != "_") {
                        navController.navigate(
                            Routes.cameraForLoad(loadId, tripId, loadDate),
                        ) { launchSingleTop = true }
                    } else {
                        navController.navigate(Routes.CAMERA) { launchSingleTop = true }
                    }
                },
                attachLoadId = loadId.takeIf { it.isNotBlank() && it != "_" },
                attachTripId = tripId.takeIf { it.isNotBlank() && it != "_" },
                attachLoadDate = loadDate,
            )
        }
    }
    composable(
        route = Routes.GALLERY,
        arguments = listOf(navArgument("tab") { type = NavType.StringType }),
        enterTransition = { navModalEnter(reduceMotion) },
        exitTransition = { navModalExit(reduceMotion) },
        popEnterTransition = { navModalPopEnter(reduceMotion) },
        popExitTransition = { navModalPopExit(reduceMotion) },
    ) { entry ->
        val tab = GalleryKind.fromRoute(Uri.decode(entry.arguments?.getString("tab").orEmpty()))
        GalleryScreen(
            initialTab = tab,
            onBack = { navController.popBackStack() },
            onOpenLoad = { kind, loadKey ->
                navController.navigate(Routes.galleryLoad(kind.route, loadKey))
            },
            onTakePhoto = { navController.navigate(Routes.CAMERA) { launchSingleTop = true } },
            onScan = { navController.navigate(Routes.SCANNER) { launchSingleTop = true } },
        )
    }
    composable(
        route = Routes.SCAN_GALLERY,
        enterTransition = { navModalEnter(reduceMotion) },
        exitTransition = { navModalExit(reduceMotion) },
        popEnterTransition = { navModalPopEnter(reduceMotion) },
        popExitTransition = { navModalPopExit(reduceMotion) },
    ) {
        GalleryScreen(
            initialTab = GalleryKind.SCANS,
            onBack = { navController.popBackStack() },
            onOpenLoad = { kind, loadKey ->
                navController.navigate(Routes.galleryLoad(kind.route, loadKey))
            },
            onTakePhoto = { navController.navigate(Routes.CAMERA) { launchSingleTop = true } },
            onScan = { navController.navigate(Routes.SCANNER) { launchSingleTop = true } },
        )
    }
    composable(
        route = Routes.PHOTO_GALLERY,
        enterTransition = { navModalEnter(reduceMotion) },
        exitTransition = { navModalExit(reduceMotion) },
        popEnterTransition = { navModalPopEnter(reduceMotion) },
        popExitTransition = { navModalPopExit(reduceMotion) },
    ) {
        GalleryScreen(
            initialTab = GalleryKind.PHOTOS,
            onBack = { navController.popBackStack() },
            onOpenLoad = { kind, loadKey ->
                navController.navigate(Routes.galleryLoad(kind.route, loadKey))
            },
            onTakePhoto = { navController.navigate(Routes.CAMERA) { launchSingleTop = true } },
            onScan = { navController.navigate(Routes.SCANNER) { launchSingleTop = true } },
        )
    }
    composable(
        route = Routes.GALLERY_LOAD,
        arguments = listOf(
            navArgument("kind") { type = NavType.StringType },
            navArgument("loadKey") { type = NavType.StringType },
        ),
        enterTransition = { navModalEnter(reduceMotion) },
        exitTransition = { navModalExit(reduceMotion) },
        popEnterTransition = { navModalPopEnter(reduceMotion) },
        popExitTransition = { navModalPopExit(reduceMotion) },
    ) { entry ->
        val kind = GalleryKind.fromRoute(Uri.decode(entry.arguments?.getString("kind").orEmpty()))
        val loadKey = Uri.decode(entry.arguments?.getString("loadKey").orEmpty())
        GalleryLoadScreen(
            onBack = { navController.popBackStack() },
            onOpenItem = { itemId ->
                navController.navigate(Routes.galleryViewer(kind.route, loadKey, itemId))
            },
        )
    }
    composable(
        route = Routes.GALLERY_VIEWER,
        arguments = listOf(
            navArgument("kind") { type = NavType.StringType },
            navArgument("loadKey") { type = NavType.StringType },
            navArgument("startId") { type = NavType.StringType },
        ),
        enterTransition = { navModalEnter(reduceMotion) },
        exitTransition = { navModalExit(reduceMotion) },
        popEnterTransition = { navModalPopEnter(reduceMotion) },
        popExitTransition = { navModalPopExit(reduceMotion) },
    ) {
        GalleryViewerScreen(onBack = { navController.popBackStack() })
    }
    composable(
        route = Routes.PHOTO_DETAIL,
        arguments = listOf(navArgument("photoId") { type = NavType.StringType }),
        enterTransition = { navModalEnter(reduceMotion) },
        exitTransition = { navModalExit(reduceMotion) },
        popEnterTransition = { navModalPopEnter(reduceMotion) },
        popExitTransition = { navModalPopExit(reduceMotion) },
    ) {
        GalleryViewerScreen(onBack = { navController.popBackStack() })
    }
    composable(
        route = Routes.SCAN_DETAIL,
        arguments = listOf(navArgument("scanId") { type = NavType.StringType }),
        enterTransition = { navModalEnter(reduceMotion) },
        exitTransition = { navModalExit(reduceMotion) },
        popEnterTransition = { navModalPopEnter(reduceMotion) },
        popExitTransition = { navModalPopExit(reduceMotion) },
    ) {
        GalleryViewerScreen(onBack = { navController.popBackStack() })
    }
    composable(
        route = Routes.PAYWALL,
        enterTransition = { navForwardEnter(reduceMotion) },
        exitTransition = { navForwardExit(reduceMotion) },
        popEnterTransition = { navPopEnter(reduceMotion) },
        popExitTransition = { navPopExit(reduceMotion) },
    ) {
        PaywallScreen(onBack = { navController.popBackStack() }, closeWhenSubscribed = true)
    }
}
