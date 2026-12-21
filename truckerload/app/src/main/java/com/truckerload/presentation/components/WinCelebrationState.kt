package com.truckerload.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.motion.MotionTokens
import com.truckerload.presentation.motion.rememberMotionEnabled
import com.truckerload.presentation.theme.LocalBrandPalette
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

class WinCelebrationState {
    var playing by mutableStateOf(false)
        private set
    var token by mutableStateOf(0)
        private set

    fun play() {
        token += 1
        playing = true
    }

    fun finish() {
        playing = false
    }
}

val LocalWinCelebration = compositionLocalOf { WinCelebrationState() }

@Composable
fun WinCelebrationHost(content: @Composable () -> Unit) {
    val state = remember { WinCelebrationState() }
    CompositionLocalProvider(LocalWinCelebration provides state) {
        Box(modifier = Modifier.fillMaxSize()) {
            content()
            if (state.playing) {
                WinCelebrationOverlay(token = state.token, onFinished = state::finish)
            }
        }
    }
}

@Composable
private fun WinCelebrationOverlay(token: Int, onFinished: () -> Unit) {
    val brand = LocalBrandPalette.current
    val motion = rememberMotionEnabled()
    val scale = remember(token) { Animatable(if (motion) CHECK_START_SCALE else 1f) }
    val burst = remember(token) { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(token, motion) {
        if (motion) {
            scale.animateTo(CHECK_PEAK_SCALE, spring(dampingRatio = CHECK_BOUNCE, stiffness = Spring.StiffnessMedium))
            scale.animateTo(1f, spring(dampingRatio = CHECK_SETTLE, stiffness = Spring.StiffnessMediumLow))
            burst.animateTo(1f, tween(MotionTokens.CELEBRATION_HOLD_MS / 2))
        }
        delay(if (motion) MotionTokens.CELEBRATION_HOLD_MS.toLong() else REDUCED_HOLD_MS)
        onFinished()
    }
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (motion) {
            GoldBurst(progress = burst.value, gold = brand.goldStart, highlight = brand.goldEnd)
        }
        Icon(
            imageVector = AppIcons.CheckCircle,
            contentDescription = null,
            tint = brand.goldStart,
            modifier = Modifier
                .size(72.dp)
                .graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                },
        )
    }
}

@Composable
private fun GoldBurst(progress: Float, gold: Color, highlight: Color) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val cx = size.width / HALF
        val cy = size.height / HALF
        val radius = BURST_START_DP.dp.toPx() + progress * BURST_TRAVEL_DP.dp.toPx()
        repeat(BURST_COUNT) { i ->
            val angle = (i / BURST_COUNT.toFloat()) * (Math.PI * FULL_TURN)
            val dist = radius * (BURST_NEAR + (i % BURST_BANDS) * BURST_BAND)
            val px = cx + cos(angle).toFloat() * dist
            val py = cy + sin(angle).toFloat() * dist
            val alpha = (1f - progress).coerceIn(0f, 1f)
            drawCircle(
                color = if (i % 2 == 0) gold.copy(alpha = alpha) else highlight.copy(alpha = alpha),
                radius = (BURST_DOT - progress * BURST_SHRINK).coerceAtLeast(BURST_DOT_MIN).dp.toPx(),
                center = Offset(px, py),
            )
        }
    }
}

private const val BURST_COUNT = 14
private const val CHECK_START_SCALE = 0.4f
private const val CHECK_PEAK_SCALE = 1.12f
private const val CHECK_BOUNCE = 0.42f
private const val CHECK_SETTLE = 0.7f
private const val REDUCED_HOLD_MS = 280L
private const val HALF = 2f
private const val FULL_TURN = 2.0
private const val BURST_START_DP = 36
private const val BURST_TRAVEL_DP = 88
private const val BURST_NEAR = 0.55f
private const val BURST_BANDS = 3
private const val BURST_BAND = 0.15f
private const val BURST_DOT = 4.5f
private const val BURST_SHRINK = 2f
private const val BURST_DOT_MIN = 1.5f
