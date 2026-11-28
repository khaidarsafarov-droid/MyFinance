package com.truckerload.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.truckerload.presentation.theme.BentoGlassTheme
import com.truckerload.presentation.theme.LocalBrandPalette
import com.truckerload.presentation.utils.WindowSizeClass
import com.truckerload.presentation.utils.adaptiveHorizontalPadding
import com.truckerload.presentation.utils.adaptiveVerticalPadding
import com.truckerload.presentation.utils.rememberWindowSizeClass
import com.truckerload.presentation.utils.useNavigationRail
import com.truckerload.presentation.utils.useWideTabletSidebar
import kotlinx.coroutines.launch

val LocalOpenDrawer = staticCompositionLocalOf<() -> Unit> { {} }

@Composable
fun AdaptiveScaffold(
    showMainNavigation: Boolean,
    currentRoute: String?,
    onNavigate: (String) -> Unit,
    onQuickAction: () -> Unit,
    onDrawerNavigate: (DrawerDestination) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (PaddingValues) -> Unit,
) {
    val tabletChrome = useNavigationRail()
    val useDrawer = shouldEnableModalNavigationDrawer(
        showMainNavigation = showMainNavigation,
        tabletChrome = tabletChrome,
    )
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    // Preserve NavHost + SharedTransitionLayout across drawer and phone/tablet switches.
    val latestContent by rememberUpdatedState(content)
    val movableContent = remember {
        movableContentOf<PaddingValues> { padding -> latestContent(padding) }
    }
    val body: @Composable () -> Unit = {
        AdaptiveScaffoldBody(
            modifier = modifier,
            showMainNavigation = showMainNavigation,
            tabletChrome = tabletChrome,
            currentRoute = currentRoute,
            onNavigate = onNavigate,
            onQuickAction = onQuickAction,
            onDrawerNavigate = onDrawerNavigate,
            content = movableContent,
        )
    }

    if (useDrawer) {
        CompositionLocalProvider(
            LocalOpenDrawer provides { scope.launch { drawerState.open() } },
        ) {
            ModalNavigationDrawer(
                drawerState = drawerState,
                gesturesEnabled = true,
                drawerContent = {
                    AppDrawerContent(
                        onNavigate = onDrawerNavigate,
                        onClose = { scope.launch { drawerState.close() } },
                        currentRoute = currentRoute,
                    )
                },
            ) {
                body()
            }
        }
    } else {
        CompositionLocalProvider(LocalOpenDrawer provides {}) {
            body()
        }
    }
}

@Composable
private fun AdaptiveScaffoldBody(
    showMainNavigation: Boolean,
    tabletChrome: Boolean,
    currentRoute: String?,
    onNavigate: (String) -> Unit,
    onQuickAction: () -> Unit,
    onDrawerNavigate: (DrawerDestination) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (PaddingValues) -> Unit,
) {
    val sizeClass = rememberWindowSizeClass()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BentoGlassTheme.ScreenBackground),
    ) {
        when {
            tabletChrome && showMainNavigation -> {
                TabletScaffold(
                    modifier = modifier,
                    sizeClass = sizeClass,
                    currentRoute = currentRoute,
                    onNavigate = onNavigate,
                    onQuickAction = onQuickAction,
                    onDrawerNavigate = onDrawerNavigate,
                    content = content,
                )
            }

            else -> {
                PhoneScaffold(
                    modifier = modifier,
                    showBottomBar = showMainNavigation && !tabletChrome,
                    currentRoute = currentRoute,
                    onNavigate = onNavigate,
                    onQuickAction = onQuickAction,
                    content = content,
                )
            }
        }
    }
}

@Composable
private fun TabletScaffold(
    sizeClass: WindowSizeClass,
    currentRoute: String?,
    onNavigate: (String) -> Unit,
    onQuickAction: () -> Unit,
    onDrawerNavigate: (DrawerDestination) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (PaddingValues) -> Unit,
) {
    val horizontalPad = when (sizeClass) {
        WindowSizeClass.MEDIUM -> 16.dp
        WindowSizeClass.EXPANDED -> adaptiveHorizontalPadding()
        WindowSizeClass.COMPACT -> 16.dp
    }
    Row(modifier = modifier.fillMaxSize()) {
        TruckLogNavigationRail(
            currentRoute = currentRoute,
            onNavigate = onNavigate,
            onQuickAction = onQuickAction,
            onDrawerNavigate = onDrawerNavigate,
            compact = !useWideTabletSidebar(),
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(BentoGlassTheme.ScreenBackground)
                // Keyboard-closed inset is zero, so the rail layout does not move.
                .windowInsetsPadding(WindowInsets.ime)
                .consumeWindowInsets(WindowInsets.ime)
                .padding(
                    horizontal = horizontalPad,
                    vertical = adaptiveVerticalPadding(),
                ),
        ) {
            content(PaddingValues(0.dp))
        }
    }
}

@Composable
private fun PhoneScaffold(
    showBottomBar: Boolean,
    currentRoute: String?,
    onNavigate: (String) -> Unit,
    onQuickAction: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (PaddingValues) -> Unit,
) {
    // Pill (82) + gap under it (8) + gap above it (12) + the gesture bar.
    // Content keeps that clearance so the last row can scroll clear of the pill,
    // while the pill itself floats over the page. Top and side safe-drawing
    // insets stay on the scaffold so screens still clear the status bar.
    // When the keyboard is open it is taller than the pill, so the content ends
    // on the keyboard instead of stacking the pill clearance on top of it.
    // Resolved in the layout phase via WindowInsets so IME animation does not recompose.
    val bottomClearanceInsets = if (showBottomBar) {
        WindowInsets.navigationBars
            .add(WindowInsets(bottom = 102.dp))
            .union(WindowInsets.ime)
            .only(WindowInsetsSides.Bottom)
    } else {
        ZeroInsets
    }
    val insetSides = if (showBottomBar) {
        WindowInsetsSides.Horizontal + WindowInsetsSides.Top
    } else {
        WindowInsetsSides.Horizontal + WindowInsetsSides.Top + WindowInsetsSides.Bottom
    }
    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = modifier,
            containerColor = LocalBrandPalette.current.page,
            contentWindowInsets = WindowInsets.safeDrawing.only(insetSides),
        ) { padding ->
            Box(
                modifier = Modifier
                    .padding(padding)
                    .windowInsetsPadding(bottomClearanceInsets)
                    .consumeWindowInsets(WindowInsets.ime),
            ) {
                content(PaddingValues(0.dp))
            }
        }
        if (showBottomBar) {
            SoftBottomBar(
                currentRoute = currentRoute,
                onNavigate = onNavigate,
                onQuickAction = onQuickAction,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars),
            )
        }
    }
}

private val ZeroInsets = WindowInsets(0, 0, 0, 0)
