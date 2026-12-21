package com.truckerload.presentation.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import com.truckerload.presentation.theme.LocalReduceMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private val ReturnSpring = spring<Float>(
    dampingRatio = 0.82f,
    stiffness = Spring.StiffnessMediumLow,
)

/**
 * Interruptible swipe-down dismiss. The page tracks the finger 1:1, the
 * backdrop fades with distance, and a cancelled drag springs back.
 */
@Composable
fun SwipeDownDismissBox(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable BoxScope.(backdropAlpha: Float) -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    val scope = rememberCoroutineScope()
    val dismiss = rememberUpdatedState(onDismiss)
    val settle = remember { Animatable(0f) }
    var dragPx by remember { mutableFloatStateOf(0f) }
    var settling by remember { mutableFloatStateOf(0f) }
    var heightPx by remember { mutableFloatStateOf(1f) }
    val offset = if (settling > 0f) settle.value else dragPx
    val alpha = MotionTokens.swipeBackdropAlpha(offset, heightPx)
    val dragModifier = if (!enabled) {
        Modifier
    } else {
        Modifier.swipeDownDrag(
            SwipeDragSession(
                settle = settle,
                heightPx = { heightPx },
                drag = { dragPx },
                setDrag = { dragPx = it },
                setSettling = { settling = it },
                onDismiss = { dismiss.value() },
            ).also {
                it.scope = scope
                it.reduceMotion = reduceMotion
            },
        )
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { heightPx = it.height.toFloat().coerceAtLeast(1f) }
            .then(dragModifier),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = offset
                    this.alpha = alpha
                },
        ) {
            content(alpha)
        }
    }
}

private class SwipeDragSession(
    val settle: Animatable<Float, *>,
    val heightPx: () -> Float,
    val drag: () -> Float,
    val setDrag: (Float) -> Unit,
    val setSettling: (Float) -> Unit,
    val onDismiss: () -> Unit,
) {
    lateinit var scope: CoroutineScope
    var reduceMotion: Boolean = false
}

private fun Modifier.swipeDownDrag(session: SwipeDragSession): Modifier = pointerInput(session.reduceMotion) {
    val tracker = VelocityTracker()
    detectVerticalDragGestures(
        onDragStart = {
            tracker.resetTracking()
            session.scope.launch { session.settle.stop() }
            session.setSettling(0f)
        },
        onVerticalDrag = { change, amount ->
            tracker.addPosition(change.uptimeMillis, change.position)
            session.setDrag((session.drag() + amount).coerceAtLeast(0f))
            change.consume()
        },
        onDragEnd = {
            val velocity = tracker.calculateVelocity().y
            val released = session.drag()
            session.scope.launch {
                session.setSettling(1f)
                session.settle.snapTo(released)
                if (MotionTokens.shouldDismissSwipe(released, velocity, session.heightPx())) {
                    if (!session.reduceMotion) {
                        session.settle.animateTo(session.heightPx(), ReturnSpring)
                    }
                    session.onDismiss()
                } else {
                    session.settle.animateTo(0f, ReturnSpring)
                    session.setDrag(0f)
                    session.setSettling(0f)
                }
            }
        },
        onDragCancel = {
            val released = session.drag()
            session.scope.launch {
                session.setSettling(1f)
                session.settle.snapTo(released)
                session.settle.animateTo(0f, ReturnSpring)
                session.setDrag(0f)
                session.setSettling(0f)
            }
        },
    )
}
