package com.truckerload.presentation.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.SuspendingPointerInputModifierNode
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val PressSpring = spring<Float>(
    dampingRatio = 0.6f,
    stiffness = Spring.StiffnessMediumLow,
)
private const val PRESSED_SCALE = 0.96f
private const val SCROLL_GUARD_MS = 64L

/**
 * Card / button press: scale 0.96 with a soft spring.
 * Observes the pointer without consuming it, so clickable children still fire.
 * Delays compression slightly so scroll starts in LazyColumn do not shrink cards,
 * and avoids allocating a graphicsLayer while at rest (scale == 1f).
 * Snaps to 1 when reduce-motion is on.
 */
fun Modifier.pressScale(): Modifier = this then PressScaleElement

private data object PressScaleElement : ModifierNodeElement<PressScaleNode>() {
    override fun create(): PressScaleNode = PressScaleNode()
    override fun update(node: PressScaleNode) = Unit
    override fun InspectorInfo.inspectableProperties() {
        name = "pressScale"
    }
}

private class PressScaleNode :
    DelegatingNode(),
    LayoutModifierNode,
    CompositionLocalConsumerModifierNode {

    private val scale = Animatable(1f)
    private var pressJob: Job? = null

    init {
        delegate(
            SuspendingPointerInputModifierNode {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    if (!isAttached || currentValueOf(LocalReduceMotion)) return@awaitEachGesture
                    pressJob?.cancel()
                    pressJob = coroutineScope.launch {
                        delay(SCROLL_GUARD_MS)
                        scale.animateTo(PRESSED_SCALE, PressSpring)
                    }
                    val up = waitForUpOrCancellation()
                    pressJob?.cancel()
                    if (scale.value != 1f || up != null) {
                        coroutineScope.launch {
                            if (up != null && scale.value == 1f) {
                                // Quick tap released before SCROLL_GUARD_MS: brief pulse then release.
                                scale.animateTo(PRESSED_SCALE, PressSpring)
                            }
                            scale.animateTo(1f, PressSpring)
                        }
                    }
                }
            },
        )
    }

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            val s = scale.value
            if (s == 1f) {
                placeable.place(0, 0)
            } else {
                placeable.placeWithLayer(0, 0) {
                    scaleX = s
                    scaleY = s
                }
            }
        }
    }
}
