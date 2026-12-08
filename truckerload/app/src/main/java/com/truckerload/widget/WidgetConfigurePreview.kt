package com.truckerload.widget

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.truckerload.R
import com.truckerload.widget.glance.HudGaugeGeometry
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

private object PreviewDimens {
    const val GAUGE_SMALL = 96
    const val GAUGE_REGULAR = 108
    const val GAUGE_LARGE = 124
    const val CORNER = 26
    const val PAD_H = 12
    const val PAD_V = 10
    const val SECTION_GAP = 8
    const val SHADOW = 4
    const val BUTTON_HEIGHT = 44
    const val BUTTON_RADIUS = 14
    const val ICON = 18
    const val DOT = 6
    const val PERCENT_SP = 16
    const val GROSS_SP = 12
    const val LABEL_SP = 11
    const val DAY_SP = 10
    const val TEXT_GAP = 4
    const val STROKE_RATIO = 0.075f
    const val HALF = 0.5f
    const val PROGRESS = 0.72f
    const val EMPTY_LINES = 2
}

private data class PreviewPalette(
    val bg: Color,
    val text: Color,
    val secondary: Color,
    val accent: Color,
    val hero: Color,
    val track: Color,
    val pillBg: Color,
    val pillText: Color,
    val button: Color,
)

private val previewActions = listOf(
    R.drawable.ic_widget_camera to R.string.widget_camera_short,
    R.drawable.ic_widget_viewfinder to R.string.widget_scanner_short,
    R.drawable.ic_widget_diesel to R.string.widget_diesel_short,
)

/** Configure-screen stand-in for the live horseshoe HUD. Height follows the content, including on small. */
@Composable
internal fun WidgetLivePreview(
    sizeMode: WidgetSizeMode,
    showGross: Boolean,
    showPace: Boolean,
    showGoal: Boolean,
    themeMode: WidgetThemeMode,
) {
    val palette = cabinPreviewPalette(themeMode)
    val gross = if (showGross) {
        stringResource(R.string.widget_configure_preview_gross)
    } else {
        stringResource(R.string.widget_amount_hidden)
    }
    val compact = sizeMode == WidgetSizeMode.SMALL
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = PreviewDimens.SHADOW.dp,
                shape = RoundedCornerShape(PreviewDimens.CORNER.dp),
                ambientColor = palette.secondary,
            )
            .clip(RoundedCornerShape(PreviewDimens.CORNER.dp))
            .background(palette.bg)
            .padding(horizontal = PreviewDimens.PAD_H.dp, vertical = PreviewDimens.PAD_V.dp),
        verticalArrangement = Arrangement.spacedBy(PreviewDimens.SECTION_GAP.dp),
    ) {
        if (!compact) {
            Text(
                text = stringResource(R.string.widget_configure_preview_week),
                color = palette.secondary,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
            )
        }
        PreviewMetrics(compact, sizeMode, showGross, showPace, showGoal, palette, gross)
        if (!compact) {
            PreviewDayLine(palette)
        }
        PreviewActionButtons(palette)
    }
}

@Composable
private fun cabinPreviewPalette(themeMode: WidgetThemeMode): PreviewPalette {
    val dark = when (themeMode) {
        WidgetThemeMode.DARK -> true
        WidgetThemeMode.LIGHT -> false
        WidgetThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val cabin = if (dark) WidgetCabinColors.ForestDark else WidgetCabinColors.ForestLight
    return PreviewPalette(
        bg = Color(cabin.bg),
        text = Color(cabin.text),
        secondary = Color(cabin.secondary),
        accent = Color(cabin.accent),
        hero = Color(cabin.hero),
        track = Color(cabin.track),
        pillBg = Color(cabin.pillBg),
        pillText = Color(cabin.pillText),
        button = Color(cabin.actionChip),
    )
}

@Composable
private fun PreviewMetrics(
    compact: Boolean,
    sizeMode: WidgetSizeMode,
    showGross: Boolean,
    showPace: Boolean,
    showGoal: Boolean,
    palette: PreviewPalette,
    gross: String,
) {
    val gauge = when {
        compact -> PreviewDimens.GAUGE_SMALL
        sizeMode == WidgetSizeMode.LARGE -> PreviewDimens.GAUGE_LARGE
        else -> PreviewDimens.GAUGE_REGULAR
    }
    val percent = if (showGoal) stringResource(R.string.widget_preview_percent) else "—"
    val progress = if (showGoal) PreviewDimens.PROGRESS else 0f
    if (compact) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            PreviewHorseshoe(palette, gauge, progress, percent, gross)
            PreviewSide(showGross, showPace, showGoal, palette, center = true)
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PreviewDimens.SECTION_GAP.dp),
        ) {
            PreviewHorseshoe(palette, gauge, progress, percent, gross)
            PreviewSide(showGross, showPace, showGoal, palette, center = false, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun PreviewHorseshoe(palette: PreviewPalette, gaugeDp: Int, progress: Float, percent: String, gross: String) {
    val gauge = gaugeDp.dp
    Box(modifier = Modifier.size(gauge), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(gauge)) {
            val stroke = this.size.minDimension * PreviewDimens.STROKE_RATIO
            val inset = stroke * PreviewDimens.HALF
            val arc = Size(this.size.width - inset - inset, this.size.height - inset - inset)
            val topLeft = Offset(inset, inset)
            val style = Stroke(width = stroke, cap = StrokeCap.Round)
            drawArc(
                color = palette.track,
                startAngle = HudGaugeGeometry.START_DEG,
                sweepAngle = HudGaugeGeometry.SWEEP_DEG,
                useCenter = false,
                topLeft = topLeft,
                size = arc,
                style = style,
            )
            if (progress > 0f) {
                drawArc(
                    color = palette.accent,
                    startAngle = HudGaugeGeometry.START_DEG,
                    sweepAngle = HudGaugeGeometry.SWEEP_DEG * progress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arc,
                    style = style,
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = percent,
                color = palette.accent,
                fontWeight = FontWeight.Bold,
                fontSize = PreviewDimens.PERCENT_SP.sp,
                maxLines = 1,
            )
            Text(
                text = gross,
                color = palette.hero,
                fontWeight = FontWeight.Bold,
                fontSize = PreviewDimens.GROSS_SP.sp,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun PreviewSide(
    showGross: Boolean,
    showPace: Boolean,
    showGoal: Boolean,
    palette: PreviewPalette,
    center: Boolean,
    modifier: Modifier = Modifier,
) {
    val align = if (center) Alignment.CenterHorizontally else Alignment.Start
    val money = maskedAmount(showGross, R.string.widget_preview_goal_amount)
    val left = maskedAmount(showGross, R.string.widget_preview_left_amount)
    val rpm = maskedAmount(showGross, R.string.widget_preview_rpm_amount)
    Column(
        modifier = modifier,
        horizontalAlignment = align,
        verticalArrangement = Arrangement.spacedBy(PreviewDimens.TEXT_GAP.dp),
    ) {
        if (showGoal) {
            Text(
                text = stringResource(R.string.widget_metric_goal_value, money),
                color = palette.secondary,
                fontSize = PreviewDimens.LABEL_SP.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.widget_goal_remaining, left),
                color = palette.text,
                fontWeight = FontWeight.Bold,
                fontSize = PreviewDimens.LABEL_SP.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (showGoal && showPace) {
            Text(
                text = stringResource(R.string.widget_configure_preview_pace),
                color = palette.secondary,
                fontSize = PreviewDimens.LABEL_SP.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!showGoal && !showGross && !showPace) {
            Text(
                text = stringResource(R.string.widget_configure_preview_empty),
                color = palette.secondary,
                fontSize = PreviewDimens.LABEL_SP.sp,
                maxLines = PreviewDimens.EMPTY_LINES,
            )
        }
        PreviewRpmPill(palette, stringResource(R.string.widget_rpm_pill, rpm))
    }
}

@Composable
private fun maskedAmount(showGross: Boolean, amountRes: Int): String =
    stringResource(if (showGross) amountRes else R.string.widget_amount_hidden)

@Composable
private fun PreviewRpmPill(palette: PreviewPalette, label: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(PreviewDimens.GAUGE_LARGE.dp))
            .background(palette.pillBg)
            .padding(horizontal = PreviewDimens.SECTION_GAP.dp, vertical = PreviewDimens.TEXT_GAP.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = palette.pillText,
            fontWeight = FontWeight.Bold,
            fontSize = PreviewDimens.LABEL_SP.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun PreviewDayLine(palette: PreviewPalette) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        previewDayLabels().forEach { label ->
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(PreviewDimens.DOT.dp)
                        .clip(CircleShape)
                        .background(palette.accent),
                )
                Text(
                    text = label,
                    color = palette.secondary,
                    fontSize = PreviewDimens.DAY_SP.sp,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun previewDayLabels(): List<String> {
    val locales = LocalConfiguration.current.locales
    val locale = if (locales.isEmpty) Locale.getDefault() else locales[0]
    return DayOfWeek.values().map { day ->
        day.getDisplayName(TextStyle.NARROW_STANDALONE, locale)
    }
}

@Composable
private fun PreviewActionButtons(palette: PreviewPalette) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(PreviewDimens.SECTION_GAP.dp),
    ) {
        previewActions.forEach { (icon, labelRes) ->
            val label = stringResource(labelRes)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(PreviewDimens.BUTTON_HEIGHT.dp)
                    .clip(RoundedCornerShape(PreviewDimens.BUTTON_RADIUS.dp))
                    .background(palette.button)
                    .padding(horizontal = PreviewDimens.TEXT_GAP.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = label,
                    tint = palette.accent,
                    modifier = Modifier.size(PreviewDimens.ICON.dp),
                )
                Text(
                    text = label,
                    color = palette.text,
                    fontSize = PreviewDimens.DAY_SP.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = PreviewDimens.TEXT_GAP.dp),
                )
            }
        }
    }
}
