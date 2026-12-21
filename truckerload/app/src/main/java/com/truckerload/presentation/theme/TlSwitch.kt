package com.truckerload.presentation.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/** Material switch with an eased track color. Reduce-motion snaps the tint. */
@Composable
fun TlSwitch(checked: Boolean, onToggle: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val reduceMotion = LocalReduceMotion.current
    val spec = if (reduceMotion) snap<Color>() else tween<Color>(SWITCH_MS)
    val track by animateColorAsState(
        targetValue = if (checked) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        animationSpec = spec,
        label = "switchTrack",
    )
    Switch(
        checked = checked,
        onCheckedChange = onToggle,
        modifier = modifier,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = track,
            uncheckedThumbColor = Color.White,
            uncheckedTrackColor = track,
            uncheckedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = UNCHECKED_BORDER_ALPHA),
        ),
    )
}

private const val SWITCH_MS = 180
private const val UNCHECKED_BORDER_ALPHA = 0.35f
