package com.truckerload.presentation.premium

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.truckerload.presentation.theme.BrandPalettes
import com.truckerload.presentation.theme.LocalBrandPalette
import com.truckerload.presentation.theme.LocalReduceMotion
import com.truckerload.presentation.theme.MotionEasingEmphasizedDecelerate

private val AnnualGlow = BrandPalettes.Dark.goldStart.copy(alpha = GLOW_ALPHA)
private val AnnualGoldStart = BrandPalettes.Dark.goldStart
private val AnnualGoldEnd = BrandPalettes.Dark.goldEnd

/** Midnight & Gold halo so the annual plan reads as the recommended choice. */
fun Modifier.annualPlanGlow(enabled: Boolean): Modifier {
    if (!enabled) return this
    return this.drawBehind {
        val glow = 10.dp.toPx()
        drawRoundRect(
            brush = Brush.radialGradient(listOf(AnnualGlow, Color.Transparent)),
            topLeft = Offset(-glow / 2f, -glow / 2f),
            size = Size(size.width + glow, size.height + glow),
            cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
        )
        drawRoundRect(
            brush = Brush.horizontalGradient(listOf(AnnualGoldStart, AnnualGoldEnd)),
            cornerRadius = CornerRadius(16.dp.toPx(), 16.dp.toPx()),
            style = Stroke(width = 2.dp.toPx()),
        )
    }
}

@Composable
fun AnimatedSavingsBadge(text: String, modifier: Modifier = Modifier) {
    val brand = LocalBrandPalette.current
    val reduceMotion = LocalReduceMotion.current
    var shown by remember { mutableStateOf(reduceMotion) }
    LaunchedEffect(text, reduceMotion) { shown = true }
    val scale by animateFloatAsState(
        targetValue = if (shown) 1f else BADGE_START_SCALE,
        animationSpec = if (reduceMotion) {
            snap()
        } else {
            tween(BADGE_MS, easing = MotionEasingEmphasizedDecelerate)
        },
        label = "savingsBadge",
    )
    Text(
        text = text,
        color = brand.goldOnGold,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(Brush.horizontalGradient(listOf(brand.goldStart, brand.goldEnd)))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

private const val BADGE_START_SCALE = 0.86f
private const val BADGE_MS = 240
private const val GLOW_ALPHA = 0.4f
