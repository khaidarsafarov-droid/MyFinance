package com.truckerload.presentation.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.truckerload.presentation.theme.LocalReduceMotion
import com.truckerload.presentation.theme.MotionEasingEmphasizedDecelerate

/**
 * Dropdown that grows from the tapped anchor instead of appearing as a
 * detached block. Reduce-motion shows the menu immediately.
 */
@Composable
fun OriginAnchoredMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    origin: TransformOrigin = TransformOrigin(0f, 0f),
    offset: DpOffset = DpOffset(0.dp, 0.dp),
    containerColor: Color = MaterialTheme.colorScheme.surface,
    content: @Composable ColumnScope.() -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    val scale by animateFloatAsState(
        targetValue = if (expanded) 1f else MENU_COLLAPSED_SCALE,
        animationSpec = if (reduceMotion) snap() else tween(MENU_MS, easing = MotionEasingEmphasizedDecelerate),
        label = "originMenu",
    )
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
            transformOrigin = origin
        },
        offset = offset,
        containerColor = containerColor,
        content = content,
    )
}

private const val MENU_COLLAPSED_SCALE = 0.92f
private const val MENU_MS = 180
