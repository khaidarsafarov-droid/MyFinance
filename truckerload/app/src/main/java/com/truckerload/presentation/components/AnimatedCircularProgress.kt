package com.truckerload.presentation.components

import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.truckerload.R
import com.truckerload.domain.goal.PaceStatus
import com.truckerload.presentation.theme.AppTypography
import com.truckerload.presentation.theme.DarkGlassGradients
import com.truckerload.presentation.theme.LocalReduceMotion
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.theme.UiDimens
import com.truckerload.presentation.theme.motionDurationMs
import com.truckerload.presentation.utils.MoneyFormat

@Composable
fun AnimatedCircularProgress(
    progressPercent: Float,
    gross: Double,
    goal: Double,
    paceStatus: PaceStatus = PaceStatus.ON_TRACK,
    modifier: Modifier = Modifier,
    size: Dp = UiDimens.HomeProgressRingSize,
    strokeWidth: Dp = 12.dp,
    showPercent: Boolean = true,
    onDarkBackground: Boolean = true,
) {
    val tc = LocalTruckColors.current
    val cs = MaterialTheme.colorScheme
    val reduceMotion = LocalReduceMotion.current
    val ringMotion = remember(reduceMotion) {
        tween<Float>(motionDurationMs(reduceMotion, 450), easing = EaseOutCubic)
    }
    val animatedProgressState = animateFloatAsState(
        targetValue = progressPercent.coerceIn(0f, 100f),
        animationSpec = ringMotion,
        label = "ringProgress",
    )
    val animatedLabelState = animateFloatAsState(
        targetValue = progressPercent.coerceAtLeast(0f),
        animationSpec = ringMotion,
        label = "ringPercent",
    )
    val animatedGrossState = animateFloatAsState(
        targetValue = gross.toFloat(),
        animationSpec = remember(reduceMotion) {
            tween(motionDurationMs(reduceMotion, 350), easing = EaseOutCubic)
        },
        label = "ringGross",
    )

    val ringBrush = DarkGlassGradients.progressRing
    val onHero = MaterialTheme.colorScheme.onPrimary
    val trackColor = if (onDarkBackground) onHero.copy(alpha = 0.25f) else tc.ProgressTrack

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(size)) {
            val stroke = strokeWidth.toPx()
            val diameter = size.toPx() - stroke
            val topLeft = Offset(stroke / 2f, stroke / 2f)
            val arcSize = Size(diameter, diameter)

            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )

            val sweep = 360f * (animatedProgressState.value / 100f)
            if (sweep > 0f) {
                drawArc(
                    brush = ringBrush,
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            AnimatedGrossLabel(
                grossState = animatedGrossState,
                style = if (onDarkBackground) AppTypography.HeroNumberOnDark else AppTypography.HeroNumber,
            )
            if (goal > 0) {
                val goalFormatted = remember(goal) { MoneyFormat.formatCurrency(goal) }
                Text(
                    text = stringResource(R.string.widget_goal_out_of, goalFormatted),
                    style = if (onDarkBackground) {
                        AppTypography.Subtitle.copy(color = onHero.copy(alpha = 0.75f))
                    } else {
                        AppTypography.Subtitle
                    },
                )
            }
            if (showPercent) {
                AnimatedPercentLabel(
                    percentState = animatedLabelState,
                    style = if (onDarkBackground) {
                        AppTypography.CardTitle.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = onHero,
                        )
                    } else {
                        AppTypography.AccentNumber.copy(fontSize = 18.sp)
                    },
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun AnimatedGrossLabel(grossState: State<Float>, style: TextStyle) {
    val formatted by remember {
        derivedStateOf { MoneyFormat.formatCurrency(grossState.value.toDouble()) }
    }
    Text(text = formatted, style = style)
}

@Composable
private fun AnimatedPercentLabel(percentState: State<Float>, style: TextStyle, modifier: Modifier = Modifier) {
    val formatted by remember {
        derivedStateOf { "${percentState.value.toInt()}%" }
    }
    Text(text = formatted, style = style, modifier = modifier)
}
