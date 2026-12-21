package com.truckerload.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import com.truckerload.presentation.motion.MotionTokens
import com.truckerload.presentation.motion.rememberMotionEnabled
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Full-screen media overlay: vertical drag tracks the finger, the backdrop
 * fades with distance, and a short drag springs back. Reduce-motion still
 * allows the drag, but skips the spring settle.
 */
@Composable
fun SwipeDownDismiss(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable BoxScope.(backdropAlpha: Float) -> Unit,
) {
    val motion = rememberMotionEnabled()
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val heightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .swipeDrag(
                    SwipeDismissDrag(enabled, motion, heightPx, offset, scope, onDismiss),
                ),
        ) {
            val alpha = MotionTokens.dismissBackdropAlpha(offset.value, heightPx)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { translationY = offset.value },
            ) {
                content(alpha)
            }
        }
    }
}

private data class SwipeDismissDrag(
    val enabled: Boolean,
    val motion: Boolean,
    val heightPx: Float,
    val offset: Animatable<Float, *>,
    val scope: CoroutineScope,
    val onDismiss: () -> Unit,
)

private fun Modifier.swipeDrag(drag: SwipeDismissDrag) = pointerInput(drag.enabled, drag.motion, drag.heightPx) {
    if (!drag.enabled) return@pointerInput
    val tracker = VelocityTracker()
    detectVerticalDragGestures(
        onDragStart = { tracker.resetTracking() },
        onVerticalDrag = { change, dragAmount ->
            change.consume()
            tracker.addPosition(change.uptimeMillis, change.position)
            val next = (drag.offset.value + dragAmount).coerceAtLeast(0f)
            drag.scope.launch { drag.offset.snapTo(next) }
        },
        onDragEnd = {
            val velocity = tracker.calculateVelocity().y
            val dismiss = MotionTokens.shouldDismiss(drag.offset.value, velocity, drag.heightPx)
            drag.scope.launch {
                settle(dismiss, drag.motion, drag.heightPx, drag.offset, drag.onDismiss)
            }
        },
        onDragCancel = {
            drag.scope.launch {
                if (drag.motion) {
                    drag.offset.animateTo(0f, spring())
                } else {
                    drag.offset.snapTo(0f)
                }
            }
        },
    )
}

private suspend fun settle(dismiss: Boolean, motion: Boolean, h: Float, y: Animatable<Float, *>, done: () -> Unit) {
    if (dismiss) {
        if (motion) {
            y.animateTo(h, spring(stiffness = Spring.StiffnessMedium))
        }
        done()
    } else if (motion) {
        y.animateTo(0f, spring(dampingRatio = SETTLE_DAMPING, stiffness = Spring.StiffnessMediumLow))
    } else {
        y.snapTo(0f)
    }
}

private const val SETTLE_DAMPING = 0.82f
