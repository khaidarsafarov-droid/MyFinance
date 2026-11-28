package com.truckerload.presentation.components

import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import com.truckerload.presentation.theme.LocalReduceMotion
import com.truckerload.presentation.theme.motionDurationMs
import java.util.Locale

@Composable
fun AnimatedNumber(
    target: Double,
    modifier: Modifier = Modifier,
    format: String = "%,.0f",
    prefix: String = "",
    suffix: String = "",
    fontSize: TextUnit = MaterialTheme.typography.headlineMedium.fontSize,
    color: Color = Color.Unspecified,
    useNeon: Boolean = false,
) {
    val reduceMotion = LocalReduceMotion.current
    val animatedValueState = animateFloatAsState(
        targetValue = target.toFloat(),
        animationSpec = tween(
            motionDurationMs(reduceMotion, 800),
            easing = EaseOutCubic,
        ),
        label = "animatedNumber",
    )
    val formatted by remember(format, prefix, suffix) {
        derivedStateOf {
            prefix + String.format(Locale.US, format, animatedValueState.value.toDouble()) + suffix
        }
    }
    if (useNeon) {
        NeonText(text = formatted, modifier = modifier, fontSize = fontSize, color = color)
    } else {
        Text(
            text = formatted,
            modifier = modifier,
            style = MaterialTheme.typography.headlineMedium.copy(
                fontFeatureSettings = "tnum",
                fontWeight = FontWeight.ExtraBold,
                fontSize = fontSize,
                color = color,
            ),
        )
    }
}
