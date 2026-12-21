package com.truckerload.presentation.motion

import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.truckerload.presentation.theme.LocalReduceMotion
import com.truckerload.presentation.theme.motionDurationMs

/** Counts open sheets / preview dialogs so the host can recede the page. */
@Stable
class OverlayDepthState {
    var openCount by mutableIntStateOf(0)
        private set

    val isOpen: Boolean get() = openCount > 0

    fun acquire() {
        openCount += 1
    }

    fun release() {
        openCount = (openCount - 1).coerceAtLeast(0)
    }
}

val LocalOverlayDepth = staticCompositionLocalOf { OverlayDepthState() }

@Composable
fun OverlayDepthHost(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val state = remember { OverlayDepthState() }
    val reduceMotion = LocalReduceMotion.current
    val targetScale = MotionTokens.sheetBackgroundScale(state.isOpen, reduceMotion)
    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = tween(
            motionDurationMs(reduceMotion, MotionTokens.SHEET_DEPTH_MS),
            easing = EaseOutCubic,
        ),
        label = "overlayDepthScale",
    )
    val scrimTarget = if (state.isOpen && !reduceMotion) MotionTokens.SHEET_SCRIM_ALPHA else 0f
    val scrim by animateFloatAsState(
        targetValue = scrimTarget,
        animationSpec = tween(
            motionDurationMs(reduceMotion, MotionTokens.SHEET_DEPTH_MS),
            easing = EaseOutCubic,
        ),
        label = "overlayDepthScrim",
    )
    CompositionLocalProvider(LocalOverlayDepth provides state) {
        Box(modifier = modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    },
            ) {
                content()
            }
            if (scrim > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = scrim)),
                )
            }
        }
    }
}

/** Marks this composition as an overlay for [OverlayDepthHost]. */
@Composable
fun ReportOverlayDepth() {
    val depth = LocalOverlayDepth.current
    DisposableEffect(depth) {
        depth.acquire()
        onDispose { depth.release() }
    }
}

/**
 * [ModalBottomSheet] that recedes the page behind it.
 * Call sites keep the same parameters they already pass.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DepthModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(),
    shape: Shape = BottomSheetDefaults.ExpandedShape,
    containerColor: Color = BottomSheetDefaults.ContainerColor,
    contentColor: Color = contentColorFor(containerColor),
    tonalElevation: Dp = 0.dp,
    scrimColor: Color = BottomSheetDefaults.ScrimColor,
    dragHandle: @Composable (() -> Unit)? = { BottomSheetDefaults.DragHandle() },
    content: @Composable ColumnScope.() -> Unit,
) {
    ReportOverlayDepth()
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        shape = shape,
        containerColor = containerColor,
        contentColor = contentColor,
        tonalElevation = tonalElevation,
        scrimColor = scrimColor,
        dragHandle = dragHandle,
        content = content,
    )
}
