package com.truckerload.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.truckerload.presentation.motion.MotionTokens
import com.truckerload.presentation.motion.rememberMotionEnabled
import com.truckerload.presentation.theme.BrandPalette
import com.truckerload.presentation.theme.LocalBrandPalette
import com.truckerload.presentation.theme.UiDimens
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Segmented control whose selected pill springs between tabs, with a light
 * squash while it travels. Reduce-motion snaps the pill into place.
 */
@Composable
fun ElasticPillSelector(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    style: ElasticPillStyle = ElasticPillStyle.Surface,
    scrollable: Boolean = false,
) {
    if (labels.isEmpty()) return
    val brand = LocalBrandPalette.current
    val motion = rememberMotionEnabled()
    val slots = remember(labels.size) {
        mutableStateListOf<PillSlot>().apply { repeat(labels.size) { add(PillSlot(0f, 0f)) } }
    }
    val safeIndex = selectedIndex.coerceIn(0, labels.lastIndex)
    val target = slots.getOrElse(safeIndex) { PillSlot(0f, 0f) }
    val offset = remember { Animatable(target.x) }
    val width = remember { Animatable(target.width) }
    AnimatePill(target, motion, offset, width)
    val chrome = pillChrome(style, brand)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(percent = PILL_PERCENT))
            .background(chrome.track)
            .padding(TRACK_PAD)
            .height(UiDimens.TouchTarget),
    ) {
        PillIndicator(offset, width, motion, chrome.pill)
        PillTabs(labels, safeIndex, scrollable, chrome, slots, onSelect)
    }
}

enum class ElasticPillStyle { Surface, Hero }

private data class PillSlot(val x: Float, val width: Float)

private data class PillChrome(val track: Color, val pill: Color, val selectedText: Color, val idleText: Color)

@Composable
private fun AnimatePill(target: PillSlot, motion: Boolean, offset: Animatable<Float, *>, width: Animatable<Float, *>) {
    val spec = spring<Float>(dampingRatio = PILL_DAMPING, stiffness = Spring.StiffnessMediumLow)
    LaunchedEffect(target.x, target.width, motion) {
        if (target.width <= 0f) return@LaunchedEffect
        if (!motion) {
            offset.snapTo(target.x)
            width.snapTo(target.width)
        } else {
            launch { offset.animateTo(target.x, spec) }
            width.animateTo(target.width, spec)
        }
    }
}

@Composable
private fun PillIndicator(offset: Animatable<Float, *>, width: Animatable<Float, *>, motion: Boolean, pill: Color) {
    if (width.value <= 0f) return
    val density = LocalDensity.current
    val squash = MotionTokens.pillSquash(offset.velocity, reduceMotion = !motion)
    Box(
        modifier = Modifier
            .offset { IntOffset(offset.value.roundToInt(), 0) }
            .width(with(density) { width.value.toDp() })
            .height(UiDimens.TouchTarget - TRACK_PAD * 2)
            .graphicsLayer {
                scaleX = squash
                scaleY = SQUASH_INVERSE - squash
            }
            .clip(RoundedCornerShape(percent = PILL_PERCENT))
            .background(pill),
    )
}

@Composable
private fun PillTabs(
    labels: List<String>,
    selectedIndex: Int,
    scrollable: Boolean,
    chrome: PillChrome,
    slots: MutableList<PillSlot>,
    onSelect: (Int) -> Unit,
) {
    val rowMod = if (scrollable) Modifier.horizontalScroll(rememberScrollState()) else Modifier.fillMaxWidth()
    Row(modifier = rowMod.selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
        labels.forEachIndexed { index, label ->
            val tabMod = if (scrollable) Modifier else Modifier.weight(1f)
            PillTab(label, index == selectedIndex, tabMod, chrome, onSelect = { onSelect(index) }) {
                slots[index] = it
            }
        }
    }
}

@Composable
private fun PillTab(
    label: String,
    selected: Boolean,
    modifier: Modifier,
    chrome: PillChrome,
    onSelect: () -> Unit,
    onSlot: (PillSlot) -> Unit,
) {
    Box(
        modifier = modifier
            .heightIn(min = UiDimens.TouchTarget)
            .onGloballyPositioned { coords ->
                onSlot(PillSlot(coords.positionInParent().x, coords.size.width.toFloat()))
            }
            .selectable(selected = selected, role = Role.Tab, onClick = onSelect)
            .padding(horizontal = TAB_H_PAD, vertical = TAB_V_PAD),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) chrome.selectedText else chrome.idleText,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

private fun pillChrome(style: ElasticPillStyle, brand: BrandPalette): PillChrome {
    val hero = style == ElasticPillStyle.Hero
    return PillChrome(
        track = if (hero) Color.White.copy(alpha = HERO_TRACK_ALPHA) else brand.container,
        pill = if (hero) brand.goldStart else brand.primary,
        selectedText = if (hero) brand.goldOnGold else brand.onPrimary,
        idleText = if (hero) brand.heroText else brand.textPrimary,
    )
}

private const val PILL_PERCENT = 50
private const val PILL_DAMPING = 0.72f
private const val SQUASH_INVERSE = 2f
private const val HERO_TRACK_ALPHA = 0.12f
private val TRACK_PAD = 3.dp
private val TAB_H_PAD = 12.dp
private val TAB_V_PAD = 8.dp
