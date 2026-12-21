package com.truckerload.presentation.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.truckerload.presentation.theme.LocalBrandPalette
import com.truckerload.presentation.theme.LocalReduceMotion
import kotlin.math.abs
import kotlin.math.roundToInt

private val PillSpring = spring<Float>(
    dampingRatio = 0.72f,
    stiffness = Spring.StiffnessMediumLow,
)

/**
 * Segmented control whose active pill springs between tabs and squashes
 * slightly while it travels. Reduce-motion snaps with no stretch.
 */
@Composable
fun ElasticPillSelector(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    trackColor: Color = LocalBrandPalette.current.container,
    pillColor: Color = LocalBrandPalette.current.primary,
    selectedLabelColor: Color = LocalBrandPalette.current.onPrimary,
    unselectedLabelColor: Color = LocalBrandPalette.current.textPrimary,
) {
    if (labels.isEmpty()) return
    val reduceMotion = LocalReduceMotion.current
    val safeIndex = selectedIndex.coerceIn(0, labels.lastIndex)
    val density = LocalDensity.current
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(MotionTokens.TOUCH_TARGET_DP.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(trackColor)
            .padding(3.dp)
            .selectableGroup(),
    ) {
        val tabWidthPx = with(density) { maxWidth.toPx() } / labels.size
        val indicator = remember { Animatable(safeIndex.toFloat()) }
        var travel by remember { mutableFloatStateOf(0f) }
        LaunchedEffect(safeIndex, reduceMotion, labels.size) {
            val target = safeIndex.toFloat()
            if (reduceMotion) {
                indicator.snapTo(target)
                travel = 0f
            } else {
                indicator.animateTo(target, PillSpring) {
                    travel = abs(value - target).coerceAtMost(1f)
                }
                travel = 0f
            }
        }
        val (stretchX, stretchY) = if (reduceMotion) {
            1f to 1f
        } else {
            MotionTokens.pillStretch(travel)
        }
        Box(
            modifier = Modifier
                .offset { IntOffset((indicator.value * tabWidthPx).roundToInt(), 0) }
                .width(with(density) { tabWidthPx.toDp() })
                .fillMaxHeight()
                .graphicsLayer {
                    scaleX = stretchX
                    scaleY = stretchY
                }
                .clip(RoundedCornerShape(percent = 50))
                .background(pillColor),
        )
        PillLabels(
            labels = labels,
            selectedIndex = safeIndex,
            onSelect = onSelect,
            selectedLabelColor = selectedLabelColor,
            unselectedLabelColor = unselectedLabelColor,
        )
    }
}

@Composable
private fun PillLabels(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    selectedLabelColor: Color,
    unselectedLabelColor: Color,
) {
    Row(modifier = Modifier.fillMaxSize()) {
        labels.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .selectable(
                        selected = selected,
                        role = Role.Tab,
                        onClick = { onSelect(index) },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    color = if (selected) selectedLabelColor else unselectedLabelColor,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
            }
        }
    }
}
