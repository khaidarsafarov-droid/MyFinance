package com.truckerload.presentation.theme

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/** True when the user opted into reduce-motion or the system animator scale is off. */
val LocalReduceMotion = compositionLocalOf { false }

/** Emphasized decelerate — enter / expand (motion spec). */
val MotionEasingEmphasizedDecelerate = CubicBezierEasing(0.3f, 0f, 0.1f, 1f)

/**
 * Exit easing that keeps moving for the whole duration.
 * Cubic (0.3, 0, 0.8, 0.15) stays near zero until the last third, so a page
 * looked frozen mid-screen and then jumped. This curve leaves immediately.
 */
val MotionEasingEmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 1f, 1f)

/**
 * One clock for the slide and the fade. Predictive back seeks this spec;
 * a shorter fade used to finish halfway and park the returning page.
 * 280ms sits in the Pixel / Material shared-axis band (250–300).
 */
const val MotionPushDurationMs = 280

/** Fade-through for top-level tabs. Same length in and out, no gap. */
const val MotionTabDurationMs = 250

/** Full-window travel so back/forward is one continuous slide, not a 30dp nudge. */
private fun pageTravelPx(fullSizePx: Int): Int = fullSizePx.coerceAtLeast(1)

/**
 * System animator scale, re-read whenever the host resumes so a change in
 * system settings applies without recreating the activity. This is the single
 * source for [MotionPolicy.rememberReduceMotion] and [TruckerLoadTheme].
 */
@Composable
fun rememberSystemReduceMotion(): Boolean {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var reduced by remember { mutableStateOf(MotionPolicy.isSystemReducedMotion(context)) }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                reduced = MotionPolicy.isSystemReducedMotion(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        reduced = MotionPolicy.isSystemReducedMotion(context)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return reduced
}

/** FAB → add-load container transform. Instant when reduce-motion is on. */
fun navAddLoadEnter(reduceMotion: Boolean = false): EnterTransition {
    if (reduceMotion) return fadeIn(animationSpec = tween(0))
    return fadeIn(animationSpec = tween(MotionPushDurationMs, easing = MotionEasingEmphasizedDecelerate)) +
        scaleIn(
            animationSpec = tween(MotionPushDurationMs, easing = MotionEasingEmphasizedDecelerate),
            initialScale = 0.92f,
            transformOrigin = TransformOrigin(0.9f, 1f),
        )
}

fun navAddLoadExit(reduceMotion: Boolean = false): ExitTransition {
    if (reduceMotion) return fadeOut(animationSpec = tween(0))
    return fadeOut(animationSpec = tween(MotionPushDurationMs, easing = MotionEasingEmphasizedAccelerate)) +
        scaleOut(
            animationSpec = tween(MotionPushDurationMs, easing = MotionEasingEmphasizedAccelerate),
            targetScale = 0.92f,
            transformOrigin = TransformOrigin(0.9f, 1f),
        )
}

fun motionDurationMs(reduceMotion: Boolean, normalMs: Int): Int =
    if (reduceMotion) 0 else normalMs

/**
 * Tab crossfade. In and out share one duration and start together.
 * A delayed enter left a blank gap that read as a stall between tabs.
 */
fun navFadeThroughEnter(reduceMotion: Boolean = false): EnterTransition {
    if (reduceMotion) return fadeIn(animationSpec = tween(0))
    return fadeIn(
        animationSpec = tween(
            durationMillis = MotionTabDurationMs,
            easing = MotionEasingEmphasizedDecelerate,
        ),
    )
}

fun navFadeThroughExit(reduceMotion: Boolean = false): ExitTransition {
    if (reduceMotion) return fadeOut(animationSpec = tween(0))
    return fadeOut(
        animationSpec = tween(
            durationMillis = MotionTabDurationMs,
            easing = MotionEasingEmphasizedAccelerate,
        ),
    )
}

fun tabEnterTransition(reduceMotion: Boolean = false): EnterTransition =
    navFadeThroughEnter(reduceMotion)

fun tabExitTransition(reduceMotion: Boolean = false): ExitTransition =
    navFadeThroughExit(reduceMotion)

/**
 * Top-level tabs (Home, Goal, Profile). Fade-through only.
 * A horizontal slide of Home was transforming the whole journal — shared-element
 * cards included — on the same frames Weekly Goal first composed.
 * [slideSign] stays in the signature so call sites can still describe direction.
 */
@Suppress("UNUSED_PARAMETER")
fun mainTabEnter(reduceMotion: Boolean, slideSign: Int): EnterTransition =
    navFadeThroughEnter(reduceMotion)

@Suppress("UNUSED_PARAMETER")
fun mainTabExit(reduceMotion: Boolean, slideSign: Int): ExitTransition =
    navFadeThroughExit(reduceMotion)

/**
 * Forward page. Full-width slide plus a fade on the same clock.
 * Reduce-motion is an instant fade.
 */
fun navForwardEnter(reduceMotion: Boolean = false): EnterTransition {
    if (reduceMotion) return fadeIn(animationSpec = tween(0))
    return slideInHorizontally(
        animationSpec = tween(MotionPushDurationMs, easing = MotionEasingEmphasizedDecelerate),
        initialOffsetX = { fullWidth -> pageTravelPx(fullWidth) },
    ) + fadeIn(
        animationSpec = tween(MotionPushDurationMs, easing = MotionEasingEmphasizedDecelerate),
    )
}

fun navForwardExit(reduceMotion: Boolean = false): ExitTransition {
    if (reduceMotion) return fadeOut(animationSpec = tween(0))
    return slideOutHorizontally(
        animationSpec = tween(MotionPushDurationMs, easing = MotionEasingEmphasizedAccelerate),
        targetOffsetX = { fullWidth -> -pageTravelPx(fullWidth) },
    ) + fadeOut(
        animationSpec = tween(MotionPushDurationMs, easing = MotionEasingEmphasizedAccelerate),
    )
}

/**
 * Back page. The inverse of [navForwardEnter] / [navForwardExit].
 * Navigation seeks this spec for predictive back, so slide and fade
 * must share one duration or the returning page parks mid-screen.
 */
fun navPopEnter(reduceMotion: Boolean = false): EnterTransition {
    if (reduceMotion) return fadeIn(animationSpec = tween(0))
    return slideInHorizontally(
        animationSpec = tween(MotionPushDurationMs, easing = MotionEasingEmphasizedDecelerate),
        initialOffsetX = { fullWidth -> -pageTravelPx(fullWidth) },
    ) + fadeIn(
        animationSpec = tween(MotionPushDurationMs, easing = MotionEasingEmphasizedDecelerate),
    )
}

fun navPopExit(reduceMotion: Boolean = false): ExitTransition {
    if (reduceMotion) return fadeOut(animationSpec = tween(0))
    return slideOutHorizontally(
        animationSpec = tween(MotionPushDurationMs, easing = MotionEasingEmphasizedAccelerate),
        targetOffsetX = { fullWidth -> pageTravelPx(fullWidth) },
    ) + fadeOut(
        animationSpec = tween(MotionPushDurationMs, easing = MotionEasingEmphasizedAccelerate),
    )
}

/** Modal / immersive: camera, scanner, galleries. Full-height slide, same clock as the fade. */
fun navModalEnter(reduceMotion: Boolean = false): EnterTransition {
    if (reduceMotion) return fadeIn(animationSpec = tween(0))
    return slideInVertically(
        animationSpec = tween(MotionPushDurationMs, easing = MotionEasingEmphasizedDecelerate),
        initialOffsetY = { fullHeight -> pageTravelPx(fullHeight) },
    ) + fadeIn(
        animationSpec = tween(MotionPushDurationMs, easing = MotionEasingEmphasizedDecelerate),
    )
}

fun navModalExit(reduceMotion: Boolean = false): ExitTransition {
    if (reduceMotion) return fadeOut(animationSpec = tween(0))
    return fadeOut(
        animationSpec = tween(MotionPushDurationMs, easing = MotionEasingEmphasizedAccelerate),
    )
}

fun navModalPopEnter(reduceMotion: Boolean = false): EnterTransition =
    fadeIn(
        animationSpec = tween(
            motionDurationMs(reduceMotion, MotionPushDurationMs),
            easing = MotionEasingEmphasizedDecelerate,
        ),
    )

fun navModalPopExit(reduceMotion: Boolean = false): ExitTransition {
    if (reduceMotion) return fadeOut(animationSpec = tween(0))
    return slideOutVertically(
        animationSpec = tween(MotionPushDurationMs, easing = MotionEasingEmphasizedAccelerate),
        targetOffsetY = { fullHeight -> pageTravelPx(fullHeight) },
    ) + fadeOut(
        animationSpec = tween(MotionPushDurationMs, easing = MotionEasingEmphasizedAccelerate),
    )
}

/**
 * Container transform chrome for routes that already morph a shared element
 * (load card → detail). Fade only, on the same clock as the shared bounds.
 * A delayed fade-through left the card sitting mid-screen after the fade ended.
 */
fun navSharedElementEnter(reduceMotion: Boolean = false): EnterTransition {
    if (reduceMotion) return fadeIn(animationSpec = tween(0))
    return fadeIn(
        animationSpec = tween(MotionPushDurationMs, easing = MotionEasingEmphasizedDecelerate),
    )
}

fun navSharedElementExit(reduceMotion: Boolean = false): ExitTransition {
    if (reduceMotion) return fadeOut(animationSpec = tween(0))
    return fadeOut(
        animationSpec = tween(MotionPushDurationMs, easing = MotionEasingEmphasizedAccelerate),
    )
}

/** Dialog / bottom-sheet motion. Same durations as a modal route; instant when reduced. */
fun navDialogEnter(reduceMotion: Boolean = false): EnterTransition = navModalEnter(reduceMotion)

fun navDialogExit(reduceMotion: Boolean = false): ExitTransition = navModalPopExit(reduceMotion)

fun screenEnterAnimation(reduceMotion: Boolean = false) =
    fadeIn(
        animationSpec = tween(
            motionDurationMs(reduceMotion, 160),
            easing = EaseOutCubic,
        ),
    )

fun staggeredListEnter(index: Int, reduceMotion: Boolean = false) =
    if (reduceMotion) {
        fadeIn(animationSpec = tween(0))
    } else {
        fadeIn(
            animationSpec = tween(
                180,
                delayMillis = com.truckerload.presentation.motion.MotionTokens.staggerDelayMs(index, false),
                easing = EaseOutCubic,
            ),
        ) + scaleIn(
            animationSpec = tween(
                180,
                delayMillis = com.truckerload.presentation.motion.MotionTokens.staggerDelayMs(index, false),
                easing = EaseOutCubic,
            ),
            initialScale = 0.98f,
        )
    }

@Composable
fun StaggeredAnimatedItem(
    index: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    AnimatedVisibility(
        visible = true,
        enter = staggeredListEnter(index, reduceMotion),
        modifier = modifier,
    ) {
        content()
    }
}

fun Modifier.neoGlassPressScale(): Modifier = pressScale()
