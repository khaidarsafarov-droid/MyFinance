package com.truckerload.presentation.premium

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.premium.PremiumFeature
import com.truckerload.presentation.components.TlButton
import com.truckerload.presentation.theme.LocalBrandPalette

/** Quiet badge on the Premium screens while the in-app trial runs: «Premium: осталось N дн.». */
@Composable
fun PremiumTrialBadge(daysLeft: Int, modifier: Modifier = Modifier) {
    if (daysLeft <= 0) return
    val brand = LocalBrandPalette.current
    Text(
        text = pluralStringResource(R.plurals.premium_trial_badge, daysLeft, daysLeft),
        color = brand.goldTagText,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier
            .clip(CircleShape)
            .background(brand.goldTagBg)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/**
 * The real screen, blurred and untouchable, with one gold card on top: «Посчитано по вашим
 * N грузам — открыть в Premium». Nothing is hidden from the driver's data elsewhere; the
 * journal stays free. Before Android 12 (no blur) a denser scrim hides the numbers.
 */
@Composable
fun PremiumBlurTeaser(feature: PremiumFeature, onBack: () -> Unit, content: @Composable () -> Unit) {
    val brand = LocalBrandPalette.current
    val counts by rememberJournalLoadCount()
    var paywall by remember { mutableStateOf(false) }
    val canBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .blur(TEASER_BLUR)
                .clearAndSetSemantics { },
        ) {
            content()
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(brand.page.copy(alpha = if (canBlur) SCRIM_WITH_BLUR else SCRIM_NO_BLUR))
                // Swallow every touch so the blurred screen cannot be used.
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) awaitPointerEvent().changes.forEach { it.consume() }
                    }
                },
        )
        TeaserCard(
            feature = feature,
            loads = counts,
            onOpen = { paywall = true },
            onBack = onBack,
            modifier = Modifier
                .align(Alignment.Center)
                .safeDrawingPadding()
                .padding(24.dp),
        )
    }
    if (paywall) PremiumPaywallOverlay(feature = feature, onDismiss = { paywall = false })
}

@Composable
private fun TeaserCard(
    feature: PremiumFeature,
    loads: Int,
    onOpen: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val brand = LocalBrandPalette.current
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(brand.card)
            .border(2.dp, brand.goldEnd, shape)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Same card as iOS PremiumBlurredTeaser: lock, the count, one button, what stays free.
        com.truckerload.presentation.components.DashboardPremiumTag(locked = true)
        Text(
            text = if (loads > 0) {
                pluralStringResource(R.plurals.premium_teaser_counted, loads, loads)
            } else {
                stringResource(paywallHeadline(feature))
            },
            color = brand.textPrimary,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        TlButton(onClick = onOpen, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.premium_teaser_open))
        }
        Text(
            text = stringResource(R.string.premium_locked_free_note),
            color = brand.textSecondary,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
        )
        TextButton(onClick = onBack) { Text(stringResource(R.string.common_back)) }
    }
}

private val TEASER_BLUR = 14.dp
private const val SCRIM_WITH_BLUR = 0.35f
private const val SCRIM_NO_BLUR = 0.88f
