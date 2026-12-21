package com.truckerload.presentation.motion

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.truckerload.presentation.theme.LocalReduceMotion
import com.truckerload.presentation.theme.motionDurationMs

/** Eased track + thumb. Reduce-motion snaps. Hit area stays 48 dp. */
@Composable
fun AppSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier) {
    AppSwitchBody(checked, onCheckedChange, modifier, enabled = true)
}

@Composable
fun AppSwitch(checked: Boolean, enabled: Boolean, onCheckedChange: ((Boolean) -> Unit)?) {
    AppSwitchBody(checked, onCheckedChange, Modifier, enabled)
}

@Composable
private fun AppSwitchBody(checked: Boolean, onChange: ((Boolean) -> Unit)?, modifier: Modifier, enabled: Boolean) {
    val reduceMotion = LocalReduceMotion.current
    val duration = motionDurationMs(reduceMotion, SWITCH_MS)
    val track by animateColorAsState(
        targetValue = if (checked) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        animationSpec = tween(duration, easing = EaseOutCubic),
        label = "switchTrack",
    )
    val thumbX by animateDpAsState(
        targetValue = if (checked) 22.dp else 2.dp,
        animationSpec = tween(duration, easing = EaseOutCubic),
        label = "switchThumb",
    )
    val clickable = if (onChange != null) {
        Modifier.toggleable(
            value = checked,
            enabled = enabled,
            role = Role.Switch,
            onValueChange = onChange,
        )
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .size(width = 52.dp, height = MotionTokens.TOUCH_TARGET_DP.dp)
            .then(clickable),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .width(46.dp)
                .height(28.dp)
                .clip(RoundedCornerShape(percent = 50))
                .background(track.copy(alpha = if (enabled) 1f else 0.45f)),
        ) {
            Box(
                modifier = Modifier
                    .offset { IntOffset(thumbX.roundToPx(), 3.dp.roundToPx()) }
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color.White),
            )
        }
    }
}

private const val SWITCH_MS = 180
