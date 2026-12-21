package com.truckerload.presentation.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOutCubic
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
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.LocalBrandPalette
import com.truckerload.presentation.theme.LocalReduceMotion
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

@Stable
class CelebrationController {
    var playId by mutableIntStateOf(0)
        private set

    fun play() {
        playId += 1
    }
}

val LocalCelebration = staticCompositionLocalOf { CelebrationController() }

@Composable
fun CelebrationHost(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val controller = remember { CelebrationController() }
    CompositionLocalProvider(LocalCelebration provides controller) {
        Box(modifier = modifier.fillMaxSize()) {
            content()
            CelebrationOverlay(playId = controller.playId)
        }
    }
}

@Composable
private fun CelebrationOverlay(playId: Int) {
    if (playId == 0) return
    val reduceMotion = LocalReduceMotion.current
    val brand = LocalBrandPalette.current
    val check = remember(playId) { Animatable(if (reduceMotion) 1f else CHECK_START) }
    val burst = remember(playId) { Animatable(if (reduceMotion) 1f else 0f) }
    val fade = remember(playId) { Animatable(1f) }
    LaunchedEffect(playId, reduceMotion) {
        if (reduceMotion) {
            check.snapTo(1f)
            burst.snapTo(1f)
            delay(MotionTokens.CELEBRATION_HOLD_MS)
            fade.snapTo(0f)
            return@LaunchedEffect
        }
        check.animateTo(
            1f,
            spring(dampingRatio = CHECK_DAMPING, stiffness = Spring.StiffnessMedium),
        )
        burst.animateTo(1f, tween(BURST_MS, easing = EaseOutCubic))
        delay(MotionTokens.CELEBRATION_HOLD_MS)
        fade.animateTo(0f, tween(FADE_MS, easing = EaseOutCubic))
    }
    if (fade.value <= 0f) return
    CelebrationMark(
        fade = fade.value,
        burst = burst.value,
        check = check.value,
        showParticles = !reduceMotion,
        gold = brand.goldStart,
    )
}

@Composable
private fun CelebrationMark(fade: Float, burst: Float, check: Float, showParticles: Boolean, gold: Color) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = fade },
        contentAlignment = Alignment.Center,
    ) {
        if (showParticles) GoldBurst(burst = burst, gold = gold)
        Icon(
            imageVector = AppIcons.CheckCircle,
            contentDescription = stringResource(R.string.a11y_celebration),
            tint = gold,
            modifier = Modifier
                .size(72.dp)
                .graphicsLayer {
                    scaleX = check
                    scaleY = check
                },
        )
    }
}

@Composable
private fun GoldBurst(burst: Float, gold: androidx.compose.ui.graphics.Color) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val reach = size.minDimension * BURST_REACH * burst
        repeat(MotionTokens.CELEBRATION_PARTICLE_COUNT) { i ->
            val angle = (i / MotionTokens.CELEBRATION_PARTICLE_COUNT.toFloat()) * FULL_TURN
            drawCircle(
                color = gold.copy(alpha = (1f - burst).coerceAtLeast(PARTICLE_MIN_ALPHA)),
                radius = PARTICLE_RADIUS,
                center = Offset(cx + cos(angle) * reach, cy + sin(angle) * reach),
            )
        }
    }
}

private const val FULL_TURN = (Math.PI * 2.0).toFloat()
private const val PARTICLE_RADIUS = 7f
private const val CHECK_START = 0.4f
private const val CHECK_DAMPING = 0.42f
private const val BURST_MS = 520
private const val FADE_MS = 180
private const val BURST_REACH = 0.22f
private const val PARTICLE_MIN_ALPHA = 0.15f
