package com.truckerload.presentation.motion

import androidx.compose.animation.core.Animatable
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

/** A load card slides in only when it was just saved. Older rows stay still. */
internal object LoadArrival {
    const val WINDOW_MS = 1_600L

    fun shouldPlay(parsedAt: Long, now: Long): Boolean {
        if (parsedAt <= 0L) return false
        val age = now - parsedAt
        return age in 0..WINDOW_MS
    }
}

/**
 * Plays a short arrival only for a just-saved load.
 *
 * [now] is captured once per [parsedAt] when omitted, so the default does not
 * invalidate skipping on every composition. All Compose calls run
 * unconditionally so this stays legal when [play] or [finished] changes.
 * The graphics layer is attached only while the arrival is in flight.
 */
@Composable
internal fun Modifier.arriveIfRecent(parsedAt: Long, now: Long? = null): Modifier {
    val motion = rememberMotionEnabled()
    val effectiveNow = now ?: remember(parsedAt) { System.currentTimeMillis() }
    val play = motion && LoadArrival.shouldPlay(parsedAt, effectiveNow)
    var finished by remember(parsedAt) { mutableStateOf(false) }
    val progress = remember(parsedAt) { Animatable(if (play) 0f else 1f) }
    LaunchedEffect(parsedAt, play) {
        if (play) {
            finished = false
            progress.snapTo(0f)
            progress.animateTo(1f, tween(durationMillis = 280))
            finished = true
        } else {
            progress.snapTo(1f)
            finished = true
        }
    }
    if (!play || finished) return this
    return this.graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * 28.dp.toPx()
    }
}
