package com.truckerload.presentation.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.truckerload.presentation.motion.MotionTokens
import com.truckerload.presentation.theme.LocalReduceMotion
import com.truckerload.presentation.theme.MotionEasingEmphasizedDecelerate

/** Counts open sheets so the host can scale and dim the page behind them. */
class OverlayDepthState {
    var openCount by mutableIntStateOf(0)
        private set

    fun push() {
        openCount += 1
    }

    fun pop() {
        openCount = (openCount - 1).coerceAtLeast(0)
    }
}

val LocalOverlayDepth = compositionLocalOf { OverlayDepthState() }

@Composable
fun OverlayDepthHost(content: @Composable () -> Unit) {
    val state = remember { OverlayDepthState() }
    val reduceMotion = LocalReduceMotion.current
    val open = state.openCount > 0
    val spec = if (reduceMotion) {
        snap()
    } else {
        tween<Float>(MotionTokens.SHEET_DURATION_MS, easing = MotionEasingEmphasizedDecelerate)
    }
    val progress by animateFloatAsState(
        targetValue = if (open) 1f else 0f,
        animationSpec = spec,
        label = "overlayDepth",
    )
    CompositionLocalProvider(LocalOverlayDepth provides state) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val scale = MotionTokens.sheetScale(progress, reduceMotion)
                        scaleX = scale
                        scaleY = scale
                    },
            ) {
                content()
            }
            val scrim = MotionTokens.sheetScrimAlpha(progress, reduceMotion)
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

@Composable
fun RegisterOverlayDepth() {
    val depth = LocalOverlayDepth.current
    DisposableEffect(depth) {
        depth.push()
        onDispose { depth.pop() }
    }
}

/**
 * App sheet: same Material sheet, plus background scale/dim on the host.
 * Reduce-motion keeps the page still.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TlModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(),
    containerColor: Color = Color.Unspecified,
    content: @Composable () -> Unit,
) {
    RegisterOverlayDepth()
    val color = if (containerColor == Color.Unspecified) {
        MaterialTheme.colorScheme.surface
    } else {
        containerColor
    }
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        containerColor = color,
        scrimColor = Color.Black.copy(alpha = SHEET_SCRIM),
        content = { content() },
    )
}

private const val SHEET_SCRIM = 0.22f
