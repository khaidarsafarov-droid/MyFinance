package com.truckerload.presentation.motion

import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.truckerload.presentation.theme.LocalReduceMotion
import com.truckerload.presentation.theme.motionDurationMs

/**
 * Dropdown that scales out of the tapped anchor (top-end by default, matching
 * overflow buttons on the trailing edge).
 */
@Composable
fun OriginAnchoredMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    transformOrigin: TransformOrigin = TransformOrigin(1f, 0f),
    content: @Composable ColumnScope.() -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    val expandedState = remember { MutableTransitionState(false) }
    expandedState.targetState = expanded
    if (!expandedState.currentState && !expandedState.targetState) return
    val transition = rememberTransition(expandedState, label = "originMenu")
    val duration = motionDurationMs(reduceMotion, MENU_MS)
    val scale by transition.animateFloat(
        transitionSpec = { tween(duration, easing = EaseOutCubic) },
        label = "originMenuScale",
    ) { open -> if (open) 1f else MENU_CLOSED_SCALE }
    val alpha by transition.animateFloat(
        transitionSpec = { tween(duration, easing = EaseOutCubic) },
        label = "originMenuAlpha",
    ) { open -> if (open) 1f else 0f }
    Popup(
        alignment = Alignment.TopEnd,
        offset = IntOffset(0, 0),
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true),
    ) {
        Surface(
            modifier = modifier
                .width(IntrinsicSize.Max)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    this.alpha = alpha
                    this.transformOrigin = transformOrigin
                },
            shape = MaterialTheme.shapes.medium,
            tonalElevation = 3.dp,
            shadowElevation = 6.dp,
        ) {
            Column(content = content)
        }
    }
}

private const val MENU_MS = 180
private const val MENU_CLOSED_SCALE = 0.86f
