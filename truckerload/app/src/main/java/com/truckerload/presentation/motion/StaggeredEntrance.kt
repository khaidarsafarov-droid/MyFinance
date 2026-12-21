package com.truckerload.presentation.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * True only during the first [MotionTokens.ENTRANCE_WINDOW_MS] after this
 * composition enters. Later items (scroll, filter) skip the cascade.
 */
@Composable
fun rememberEntranceWindow(key: Any? = Unit): Boolean {
    val motion = rememberMotionEnabled()
    var open by remember(key) { mutableStateOf(motion) }
    LaunchedEffect(key, motion) {
        if (!motion) {
            open = false
            return@LaunchedEffect
        }
        open = true
        delay(MotionTokens.ENTRANCE_WINDOW_MS.toLong())
        open = false
    }
    return open && motion
}

/**
 * Fast cascade for a card that appears with its screen. Plays once per
 * [play] window; recomposition and scroll-back stay still.
 */
@Composable
fun Modifier.staggeredEntrance(index: Int, play: Boolean): Modifier {
    val motion = rememberMotionEnabled()
    val shouldPlay = play && motion
    var finished by remember { mutableStateOf(!shouldPlay) }
    val progress = remember { Animatable(if (shouldPlay) 0f else 1f) }
    LaunchedEffect(shouldPlay) {
        if (!shouldPlay) {
            progress.snapTo(1f)
            finished = true
            return@LaunchedEffect
        }
        if (finished) return@LaunchedEffect
        progress.snapTo(0f)
        val wait = MotionTokens.staggerDelayMs(index, reduceMotion = false)
        if (wait > 0) delay(wait.toLong())
        progress.animateTo(
            1f,
            tween(MotionTokens.STAGGER_DURATION_MS, easing = EaseOutCubic),
        )
        finished = true
    }
    if (!shouldPlay || finished) return this
    return this.graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * 10.dp.toPx()
        val scale = MotionTokens.ENTRANCE_SCALE_START + MotionTokens.ENTRANCE_SCALE_RANGE * progress.value
        scaleX = scale
        scaleY = scale
    }
}
