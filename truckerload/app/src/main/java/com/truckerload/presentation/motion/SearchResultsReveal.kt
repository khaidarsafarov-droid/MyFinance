package com.truckerload.presentation.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.truckerload.presentation.theme.LocalReduceMotion

/** Soft fade when a search or filter query changes, without replaying on scroll. */
@Composable
fun Modifier.searchResultsReveal(query: String): Modifier {
    val reduceMotion = LocalReduceMotion.current
    val alpha = remember { Animatable(1f) }
    LaunchedEffect(query, reduceMotion) {
        if (reduceMotion) {
            alpha.snapTo(1f)
            return@LaunchedEffect
        }
        alpha.snapTo(MotionTokens.SEARCH_DIM_ALPHA)
        alpha.animateTo(1f, tween(MotionTokens.SEARCH_REVEAL_MS, easing = EaseOutCubic))
    }
    return this.graphicsLayer { this.alpha = alpha.value }
}
