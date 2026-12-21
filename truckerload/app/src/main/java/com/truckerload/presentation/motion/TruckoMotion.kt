package com.truckerload.presentation.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.truckerload.presentation.theme.LocalReduceMotion
import kotlinx.coroutines.delay

/**
 * One-shot cascade for a card. [playKey] survives LazyColumn recycle so a
 * scrolled-away row does not replay when it comes back.
 */
@Composable
fun Modifier.staggeredEntrance(index: Int, playKey: Any): Modifier {
    val reduceMotion = LocalReduceMotion.current
    var played by rememberSaveable(playKey) { mutableStateOf(false) }
    val progress = remember(playKey) { Animatable(if (played || reduceMotion) 1f else 0f) }
    val slidePx = with(LocalDensity.current) { MotionTokens.STAGGER_SLIDE_DP.dp.toPx() }
    LaunchedEffect(playKey, reduceMotion) {
        if (played || reduceMotion) {
            progress.snapTo(1f)
            played = true
            return@LaunchedEffect
        }
        val wait = MotionTokens.staggerDelayMs(index, reduceMotion = false).toLong()
        if (wait > 0L) delay(wait)
        progress.animateTo(
            1f,
            tween(MotionTokens.STAGGER_ENTER_MS, easing = EaseOutCubic),
        )
        played = true
    }
    if (played && progress.value == 1f) return this
    return this.graphicsLayer {
        val t = progress.value
        alpha = t
        translationY = (1f - t) * slidePx
        val scale = MotionTokens.STAGGER_INITIAL_SCALE +
            (1f - MotionTokens.STAGGER_INITIAL_SCALE) * t
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Fade + slight rise when [revealKey] changes (search / filter results).
 * Same key on recomposition stays still.
 */
@Composable
fun Modifier.progressiveReveal(revealKey: Any): Modifier {
    val reduceMotion = LocalReduceMotion.current
    val progress = remember(revealKey) { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(revealKey, reduceMotion) {
        if (reduceMotion) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(MotionTokens.STAGGER_ENTER_MS, easing = EaseOutCubic))
        }
    }
    if (progress.value == 1f) return this
    return this.graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * 8.dp.toPx()
    }
}
