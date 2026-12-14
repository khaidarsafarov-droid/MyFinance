package com.truckerload.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.data.preferences.RpmThresholds
import com.truckerload.domain.model.Load
import com.truckerload.presentation.screens.settings.RpmThresholdsViewModel
import com.truckerload.presentation.theme.AppTypography
import com.truckerload.presentation.theme.LocalBrandPalette
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.theme.UiDimens
import com.truckerload.presentation.theme.loadSharedBounds
import com.truckerload.presentation.theme.pressScale
import java.util.Locale

@Composable
fun LoadCard(
    load: Load,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    solidBackground: Boolean = false,
    wrapInCard: Boolean = true,
    rpmThresholds: RpmThresholds? = null,
    onCameraClick: (() -> Unit)? = null,
    onScanClick: (() -> Unit)? = null,
) {
    // Different branches so list rows that already mapped thresholds do not collect here.
    if (rpmThresholds != null) {
        LoadCard(
            card = rememberLoadCard(load, rpmThresholds),
            onClick = onClick,
            modifier = modifier,
            solidBackground = solidBackground,
            wrapInCard = wrapInCard,
            onCameraClick = onCameraClick,
            onScanClick = onScanClick,
        )
    } else {
        val thresholds by hiltViewModel<RpmThresholdsViewModel>().thresholds.collectAsStateWithLifecycle()
        LoadCard(
            card = rememberLoadCard(load, thresholds),
            onClick = onClick,
            modifier = modifier,
            solidBackground = solidBackground,
            wrapInCard = wrapInCard,
            onCameraClick = onCameraClick,
            onScanClick = onScanClick,
        )
    }
}

@Composable
fun LoadCard(
    card: LoadCardModel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    solidBackground: Boolean = false,
    wrapInCard: Boolean = true,
    onCameraClick: (() -> Unit)? = null,
    onScanClick: (() -> Unit)? = null,
) {
    LoadCardContent(
        card = card,
        onClick = onClick,
        modifier = modifier,
        solidBackground = solidBackground,
        wrapInCard = wrapInCard,
        onCameraClick = onCameraClick,
        onScanClick = onScanClick,
    )
}

@Suppress("LongMethod")
@Composable
private fun LoadCardContent(
    card: LoadCardModel,
    onClick: () -> Unit,
    modifier: Modifier,
    @Suppress("UNUSED_PARAMETER") solidBackground: Boolean,
    wrapInCard: Boolean,
    onCameraClick: (() -> Unit)?,
    onScanClick: (() -> Unit)?,
) {
    val tc = LocalTruckColors.current
    // Active dispute: thin red left bar. Cancelled: thin amber left bar. Resolved dispute: no bar.
    val statusBar = when {
        card.isCancelled -> tc.Warning
        card.isActiveDispute -> tc.Danger
        else -> null
    }

    val cardContent: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (statusBar != null) {
                        Modifier.drawBehind {
                            drawRect(
                                color = statusBar,
                                size = Size(3.dp.toPx(), size.height),
                            )
                        }
                    } else {
                        Modifier
                    },
                ),
        ) {
            LoadCardOptionC(
                card = card,
                onCameraClick = onCameraClick,
                onScanClick = onScanClick,
            )
        }
    }

    // Shared bounds only when this composable owns the outer card chrome.
    // SwipeableLoadCard applies [loadSharedBounds] on its Surface instead.
    val cardModifier = if (wrapInCard) {
        modifier.loadSharedBounds(card.id)
    } else {
        modifier
    }

    if (wrapInCard) {
        LoadCardSurface(
            onClick = onClick,
            modifier = cardModifier
                .fillMaxWidth()
                .heightIn(min = UiDimens.LoadCardMinHeight),
            content = { cardContent() },
        )
    } else {
        androidx.compose.foundation.layout.Box(
            modifier = cardModifier
                .fillMaxWidth()
                .heightIn(min = UiDimens.LoadCardMinHeight)
                .minimumInteractiveComponentSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                ),
        ) {
            cardContent()
        }
    }
}

/** Computes RPM. Returns null when miles are zero. */
fun computeRpm(totalRate: Double, totalMiles: Double): Double? = if (totalMiles > 0) totalRate / totalMiles else null

fun computeRpm(totalRate: com.truckerload.domain.money.Money, totalMiles: Double): Double? = computeRpm(totalRate.cents / 100.0, totalMiles)

/** RPM = Total Amount / Total Miles. */
fun formatRpm(totalRate: com.truckerload.domain.money.Money, totalMiles: Double, unitFormat: String): String =
    formatRpm(totalRate.cents / 100.0, totalMiles, unitFormat)

fun formatRpm(totalRate: Double, totalMiles: Double, unitFormat: String): String {
    if (totalMiles <= 0.0) return "—"
    val perMile = totalRate / totalMiles
    if (!com.truckerload.domain.units.DisplayUnits.isMetric) {
        return String.format(Locale.US, unitFormat, perMile)
    }
    return String.format(
        Locale.US,
        "$%.2f/km",
        com.truckerload.domain.units.MeasurementUnits.displayRatePerDistance(perMile),
    )
}

private val LoadCardShape = RoundedCornerShape(22.dp)

@Composable
internal fun LoadCardSurface(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val brand = LocalBrandPalette.current
    val border = remember(brand.cardBorder) { BorderStroke(1.dp, brand.cardBorder) }
    Surface(
        onClick = onClick,
        modifier = modifier
            .pressScale()
            .shadow(
                elevation = 4.dp,
                shape = LoadCardShape,
                ambientColor = brand.shadow,
                spotColor = brand.shadow,
            ),
        shape = LoadCardShape,
        color = brand.card,
        border = border,
        shadowElevation = 0.dp,
    ) {
        content()
    }
}

@Composable
internal fun DisputeCardChip(hadDispute: Boolean, modifier: Modifier = Modifier) {
    val label = if (hadDispute) {
        stringResource(R.string.dispute_resolved)
    } else {
        stringResource(R.string.dispute_active)
    }
    val color = if (hadDispute) LocalTruckColors.current.TextSecondary else LocalTruckColors.current.Danger
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.15f))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = AppTypography.Caption.copy(color = color),
        )
    }
}

private const val CENTS_PER_DOLLAR = 100L

/** TONU pay in whole dollars when there are no cents ("$175"), otherwise with cents. */
internal fun formatTonu(amount: com.truckerload.domain.money.Money): String {
    val decimals = if (amount.cents % CENTS_PER_DOLLAR == 0L) 0 else 2
    return com.truckerload.presentation.utils.MoneyFormat.formatCurrency(amount, decimals = decimals)
}

/** "Cancelled · TONU $175" badge on a cancelled load's card. */
@Composable
internal fun CancelledCardChip(tonu: com.truckerload.domain.money.Money, modifier: Modifier = Modifier) {
    val label = if (tonu.isPositive()) {
        stringResource(R.string.load_cancel_badge_tonu, formatTonu(tonu))
    } else {
        stringResource(R.string.load_cancel_badge)
    }
    val color = LocalTruckColors.current.Warning
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.15f))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = AppTypography.Caption.copy(color = color),
        )
    }
}
