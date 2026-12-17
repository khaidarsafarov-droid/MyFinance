package com.truckerload.presentation.utils

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Material-aligned width buckets:
 * - Compact  <600dp  — phones
 * - Medium   600–839 — portrait tablets, foldables, phones in landscape
 * - Expanded ≥840    — landscape tablets, wide split-screen panes
 */
enum class WindowSizeClass {
    COMPACT,
    MEDIUM,
    EXPANDED,
}

/** Pure width → size-class mapping (unit-testable, no Compose). */
fun windowSizeClassForWidth(widthDp: Int): WindowSizeClass = when {
    widthDp >= 840 -> WindowSizeClass.EXPANDED
    widthDp >= 600 -> WindowSizeClass.MEDIUM
    else -> WindowSizeClass.COMPACT
}

/** Smallest-width gate used by Android `sw600dp` (7–13″ tablets, not phone landscape). */
const val TABLET_SMALLEST_WIDTH_DP = 600

/** Wide labeled sidebar needs this much window width so content stays readable. */
const val WIDE_SIDEBAR_MIN_WIDTH_DP = 1024

/** True tablet / large-screen device (does not flip with orientation). */
fun isTabletDevice(smallestWidthDp: Int): Boolean =
    smallestWidthDp >= TABLET_SMALLEST_WIDTH_DP

/** Tablet chrome when this is a tablet and the current pane is still ≥600dp. */
fun useTabletChrome(smallestWidthDp: Int, widthDp: Int): Boolean =
    isTabletDevice(smallestWidthDp) && widthDp >= TABLET_SMALLEST_WIDTH_DP

/** Forest sidebar with labels; otherwise a compact icon rail. */
fun useWideTabletSidebar(smallestWidthDp: Int, widthDp: Int): Boolean =
    useTabletChrome(smallestWidthDp, widthDp) && widthDp >= WIDE_SIDEBAR_MIN_WIDTH_DP

/** Tablet-class window (portrait tablet or wide pane). */
fun isTabletClassWidth(widthDp: Int): Boolean =
    windowSizeClassForWidth(widthDp) != WindowSizeClass.COMPACT

/** Side-by-side list/detail: tablet device and an Expanded pane (not phone landscape). */
fun useTwoPaneForWidth(widthDp: Int, smallestWidthDp: Int = widthDp): Boolean =
    isTabletDevice(smallestWidthDp) && widthDp >= 840

/** Card / metric grid columns: 1 phone, 2 tablet portrait, 3 tablet landscape. */
fun adaptiveGridColumnsForWidth(
    widthDp: Int,
    compact: Int = 1,
    medium: Int = 2,
    expanded: Int = 3,
): Int = when (windowSizeClassForWidth(widthDp)) {
    WindowSizeClass.EXPANDED -> expanded
    WindowSizeClass.MEDIUM -> medium
    WindowSizeClass.COMPACT -> compact
}

@Composable
fun rememberWindowSizeClass(): WindowSizeClass {
    val width = LocalConfiguration.current.screenWidthDp
    return remember(width) { windowSizeClassForWidth(width) }
}

@Composable
fun rememberScreenWidthDp(): Int = LocalConfiguration.current.screenWidthDp

@Composable
fun rememberSmallestWidthDp(): Int = LocalConfiguration.current.smallestScreenWidthDp

@Composable
fun isLandscape(): Boolean {
    val config = LocalConfiguration.current
    return remember(config.screenWidthDp, config.screenHeightDp) {
        config.screenWidthDp > config.screenHeightDp
    }
}

/**
 * Tablet shell for this window: real tablet (sw ≥ 600) with a pane still ≥ 600dp.
 * Phone landscape stays on the phone bottom bar.
 */
@Composable
fun isTablet(): Boolean {
    val smallest = rememberSmallestWidthDp()
    val width = rememberScreenWidthDp()
    return remember(smallest, width) { useTabletChrome(smallest, width) }
}

/** Side rail (compact or wide) instead of the phone bottom bar. */
@Composable
fun useNavigationRail(): Boolean = isTablet()

/** Wide labeled sidebar; false → compact 88dp icon rail. */
@Composable
fun useWideTabletSidebar(): Boolean {
    val smallest = rememberSmallestWidthDp()
    val width = rememberScreenWidthDp()
    return remember(smallest, width) { useWideTabletSidebar(smallest, width) }
}

@Composable
fun isFoldable(): Boolean = rememberWindowSizeClass() == WindowSizeClass.MEDIUM

/** List | detail panes on tablets with an Expanded-width window. */
@Composable
fun useTwoPaneLayout(): Boolean {
    val smallest = rememberSmallestWidthDp()
    val width = rememberScreenWidthDp()
    return remember(smallest, width) { useTwoPaneForWidth(width, smallest) }
}

@Composable
fun adaptiveGridColumns(
    compact: Int = 1,
    medium: Int = 2,
    expanded: Int = 3,
): Int {
    val width = rememberScreenWidthDp()
    return remember(width, compact, medium, expanded) {
        adaptiveGridColumnsForWidth(width, compact, medium, expanded)
    }
}

/** Card / metric grid columns: 1 phone, 2 portrait tablet, 3 landscape tablet. */
@Composable
fun adaptiveCardColumns(): Int {
    val sizeClass = rememberWindowSizeClass()
    val landscape = isLandscape()
    return when {
        sizeClass == WindowSizeClass.EXPANDED && landscape -> 3
        sizeClass == WindowSizeClass.EXPANDED || sizeClass == WindowSizeClass.MEDIUM -> 2
        else -> 1
    }
}

/**
 * Journal load cards stay at most 2 columns — content (route, RPM, actions)
 * is too dense for a reliable 3-column swipeable layout.
 */
@Composable
fun adaptiveLoadColumns(): Int = adaptiveCardColumns().coerceAtMost(2)

/** Min cell size for adaptive photo grids on tablets. */
@Composable
fun adaptiveGalleryMinCellSize(): Dp {
    val columns = adaptiveCardColumns()
    return when (columns) {
        3 -> 160.dp
        2 -> 140.dp
        else -> 120.dp
    }
}

@Composable
fun adaptiveHorizontalPadding(): Dp = when (rememberWindowSizeClass()) {
    WindowSizeClass.EXPANDED -> 32.dp
    WindowSizeClass.MEDIUM -> 24.dp
    WindowSizeClass.COMPACT -> 16.dp
}

@Composable
fun adaptiveVerticalPadding(): Dp = when (rememberWindowSizeClass()) {
    WindowSizeClass.EXPANDED -> 24.dp
    WindowSizeClass.MEDIUM -> 16.dp
    WindowSizeClass.COMPACT -> 8.dp
}

@Composable
fun adaptiveTitleFontSize() = when (rememberWindowSizeClass()) {
    WindowSizeClass.EXPANDED -> 32.sp
    WindowSizeClass.MEDIUM -> 28.sp
    WindowSizeClass.COMPACT -> 24.sp
}

@Composable
fun Modifier.adaptiveContentWidth(): Modifier {
    val sizeClass = rememberWindowSizeClass()
    return then(
        when (sizeClass) {
            WindowSizeClass.EXPANDED -> fillMaxWidth().widthIn(max = 1366.dp)
            WindowSizeClass.MEDIUM -> fillMaxWidth().widthIn(max = 840.dp)
            WindowSizeClass.COMPACT -> fillMaxWidth()
        },
    )
}

@Composable
fun Modifier.adaptiveScreenPadding(): Modifier =
    padding(horizontal = adaptiveHorizontalPadding())

/**
 * Centers and caps content on phones; on tablets with a navigation rail the shell
 * already provides horizontal structure, so callers pass [useFullWidth] = true.
 */
@Composable
fun AdaptiveScreenContainer(
    modifier: Modifier = Modifier,
    useFullWidth: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    if (useFullWidth) {
        Box(modifier = modifier.fillMaxSize(), content = content)
        return
    }
    val sizeClass = rememberWindowSizeClass()
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = if (sizeClass == WindowSizeClass.COMPACT) {
            Alignment.TopStart
        } else {
            Alignment.TopCenter
        },
    ) {
        Box(
            modifier = Modifier
                .adaptiveContentWidth()
                .fillMaxSize(),
            content = content,
        )
    }
}

@Composable
fun adaptiveContentPadding(base: PaddingValues): PaddingValues {
    val horizontal = adaptiveHorizontalPadding()
    return PaddingValues(
        start = base.calculateLeftPadding(androidx.compose.ui.unit.LayoutDirection.Ltr) + horizontal,
        top = base.calculateTopPadding(),
        end = base.calculateRightPadding(androidx.compose.ui.unit.LayoutDirection.Ltr) + horizontal,
        bottom = base.calculateBottomPadding(),
    )
}

/** Max width for single-column forms (add/edit) on tablets; keeps fields readable. */
val TabletFormMaxWidth: Dp = 720.dp

/** Max width for single-column detail pages on tablets; 960 dp made lines too long to read (8#16). */
val TabletDetailMaxWidth: Dp = 800.dp

/** Max width for two-column dashboards (analytics) on tablets. */
val TabletDashboardMaxWidth: Dp = 1120.dp

/**
 * Keeps the background full-bleed but lays the children out in a centered column no wider
 * than [maxWidth] (8#7, 8#8). Narrower screens, phones included, are unchanged.
 */
fun Modifier.centeredContentWidth(maxWidth: Dp): Modifier = layout { measurable, constraints ->
    val limit = maxWidth.roundToPx()
    if (!constraints.hasBoundedWidth || constraints.maxWidth <= limit) {
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    } else {
        val narrow = constraints.copy(minWidth = minOf(constraints.minWidth, limit), maxWidth = limit)
        val inner = measurable.measure(narrow)
        val width = constraints.maxWidth
        layout(width, inner.height) { inner.place((width - inner.width) / 2, 0) }
    }
}

/**
 * Centers a phone-style single-column screen on tablets so forms and detail pages
 * keep the phone layout instead of stretching edge to edge. Phones are unchanged.
 */
@Composable
fun TabletReadableWidth(maxWidth: Dp = TabletFormMaxWidth, content: @Composable () -> Unit) {
    if (!isTablet()) {
        content()
        return
    }
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(modifier = Modifier.widthIn(max = maxWidth).fillMaxSize()) {
            content()
        }
    }
}

/** Max width for settings-style card lists on tablets. */
val TabletListMaxWidth: Dp = 840.dp

/**
 * Width-only variant of [TabletReadableWidth] for content inside scrolling columns
 * (no height fill). The screen background stays full-bleed; only the cards narrow.
 */
@Composable
fun TabletCenteredContent(maxWidth: Dp = TabletListMaxWidth, content: @Composable () -> Unit) {
    if (!isTablet()) {
        content()
        return
    }
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Box(modifier = Modifier.widthIn(max = maxWidth).fillMaxWidth()) {
            content()
        }
    }
}
