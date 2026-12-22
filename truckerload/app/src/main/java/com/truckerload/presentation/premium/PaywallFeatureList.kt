package com.truckerload.presentation.premium

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.truckerload.R
import com.truckerload.domain.premium.PaywallTimeline
import com.truckerload.domain.premium.PremiumFeature
import com.truckerload.domain.premium.PremiumPlan
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.LocalBrandPalette

internal const val TERMS_URL = "https://khaidarsafarov-droid.github.io/MyFinance/release/terms/"
internal const val PRIVACY_URL = "https://khaidarsafarov-droid.github.io/MyFinance/privacy/"

/** Gold price chip on the indigo hero. The number is always Play's formatted price. */
@Composable
internal fun PaywallPricePill(
    offer: PremiumOfferUiState,
    plan: PremiumPlan?,
    planQuotePeriod: String?,
    price: String?,
    modifier: Modifier = Modifier,
) {
    val brand = LocalBrandPalette.current
    Text(
        text = pricePillText(offer, plan, planQuotePeriod, price),
        color = brand.goldOnGold,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(Brush.horizontalGradient(listOf(brand.goldStart, brand.goldEnd)))
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

@Composable
internal fun pricePillText(
    offer: PremiumOfferUiState,
    plan: PremiumPlan?,
    freeTrialPeriod: String?,
    price: String?,
): String {
    if (!offer.loaded) return stringResource(R.string.premium_price_loading)
    if (price == null) return stringResource(R.string.premium_price_pill_no_price)
    val trial = trialLabel(freeTrialPeriod)
    val yearly = plan == PremiumPlan.YEARLY
    return when {
        trial != null && yearly -> stringResource(R.string.p0_10_paywall_pill_trial_year, trial, price)
        trial != null -> stringResource(R.string.p0_10_paywall_pill_trial_month, trial, price)
        yearly -> stringResource(R.string.p0_10_paywall_pill_price_year, price)
        else -> stringResource(R.string.p0_10_paywall_pill_price_month, price)
    }
}

/**
 * First-launch Premium offer: every paid tool, not only the Telegram bot (t740u).
 * Same claims as the iOS onboarding Premium step.
 */
@Composable
internal fun OnboardingPremiumFeatures(modifier: Modifier = Modifier) {
    val lines = listOf(
        AppIcons.Speed to R.string.paywall_short_rpm,
        AppIcons.Flag to R.string.paywall_short_week,
        AppIcons.PhotoCamera to R.string.paywall_short_photo,
        AppIcons.DocumentScanner to R.string.paywall_short_scan,
        AppIcons.Send to R.string.onboarding_premium_bullet_telegram,
        AppIcons.Receipt to R.string.onboarding_premium_bullet_tax,
        AppIcons.FileDownload to R.string.paywall_short_export,
    )
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        lines.forEach { (icon, text) -> BulletRow(icon = icon, text = stringResource(text)) }
    }
}

/** Short paywall. The locked tool's line is first: the week for Goal, export for Export. */
@Composable
internal fun PaywallBullets(feature: PremiumFeature?, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        shortBullets(feature).forEach { line ->
            BulletRow(icon = line.icon, text = line.text)
        }
    }
}

private enum class ShortBullet { WEEK, RATE, EXPORT, PHOTO, SCAN, SMART }

@Composable
private fun shortBullets(feature: PremiumFeature?): List<Bullet> {
    // The feature that opened the paywall leads the list (6#7); the rest keep the usual order.
    val lead = leadBullet(feature)
    val order = if (lead == null) DEFAULT_BULLETS else listOf(lead) + (DEFAULT_BULLETS - lead)
    return order.map { bullet ->
        when (bullet) {
            ShortBullet.WEEK -> Bullet(AppIcons.Flag, stringResource(R.string.paywall_short_week))
            ShortBullet.RATE -> Bullet(AppIcons.Speed, stringResource(R.string.paywall_short_rpm))
            ShortBullet.EXPORT -> Bullet(AppIcons.FileDownload, stringResource(R.string.paywall_short_export))
            ShortBullet.PHOTO -> Bullet(AppIcons.PhotoCamera, stringResource(R.string.paywall_short_photo))
            ShortBullet.SCAN -> Bullet(AppIcons.DocumentScanner, stringResource(R.string.paywall_short_scan))
            ShortBullet.SMART -> Bullet(AppIcons.DocumentScanner, stringResource(R.string.paywall_short_smart_import))
        }
    }
}

private val DEFAULT_BULLETS = listOf(
    ShortBullet.WEEK,
    ShortBullet.RATE,
    ShortBullet.EXPORT,
    ShortBullet.PHOTO,
    ShortBullet.SCAN,
)

private fun leadBullet(feature: PremiumFeature?): ShortBullet? = when (feature) {
    PremiumFeature.EXPORT, PremiumFeature.EXPENSE_EXPORT, PremiumFeature.TAX -> ShortBullet.EXPORT
    PremiumFeature.SCANNER -> ShortBullet.SCAN
    PremiumFeature.CAMERA -> ShortBullet.PHOTO
    PremiumFeature.ANALYTICS, PremiumFeature.MAP -> ShortBullet.RATE
    PremiumFeature.WEEKLY_GOAL -> ShortBullet.WEEK
    PremiumFeature.SMART_FILE_IMPORT -> ShortBullet.SMART
    PremiumFeature.TELEGRAM, null -> null
}

private data class Bullet(val icon: ImageVector, val text: String)

@Composable
private fun BulletRow(icon: ImageVector, text: String) {
    val brand = LocalBrandPalette.current
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(brand.goldTagBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = brand.goldTagText, modifier = Modifier.size(20.dp))
        }
        Text(
            text = text,
            color = brand.textPrimary,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}

/** Today / reminder day / trial end. Hidden by the caller when the driver is not eligible. */
@Composable
internal fun PaywallTimelineBlock(
    timeline: PaywallTimeline,
    zeroPrice: String?,
    modifier: Modifier = Modifier,
) {
    val brand = LocalBrandPalette.current
    val endBody = if (zeroPrice != null) {
        stringResource(R.string.p0_10_paywall_timeline_end_body, zeroPrice)
    } else {
        stringResource(R.string.p0_10_paywall_timeline_end_no_amount)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(brand.card)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        TimelineRow(
            title = stringResource(R.string.paywall_timeline_today),
            body = stringResource(R.string.paywall_timeline_today_body),
            last = false,
        )
        TimelineRow(
            title = stringResource(R.string.paywall_timeline_day, timeline.reminderDay),
            body = stringResource(R.string.paywall_timeline_remind_body),
            last = false,
        )
        TimelineRow(
            title = stringResource(R.string.paywall_timeline_day, timeline.trialDays),
            body = endBody,
            last = true,
        )
    }
}

@Composable
private fun TimelineRow(title: String, body: String, last: Boolean) {
    val brand = LocalBrandPalette.current
    Row(modifier = Modifier.fillMaxWidth()) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(20.dp)) {
            Box(
                modifier = Modifier
                    .padding(top = 4.dp)
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(brand.goldStart, brand.goldEnd))),
            )
            if (!last) {
                Box(
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .size(width = 2.dp, height = 28.dp)
                        .background(brand.goldTagBg),
                )
            }
        }
        Column(modifier = Modifier.padding(start = 12.dp, bottom = if (last) 0.dp else 8.dp)) {
            Text(
                title,
                color = brand.textPrimary,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(body, color = brand.textSecondary, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
internal fun PaywallLegalLinks(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        TextButton(onClick = { openLink(context, TERMS_URL) }) {
            Text(stringResource(R.string.paywall_terms_link))
        }
        TextButton(onClick = { openLink(context, PRIVACY_URL) }) {
            Text(stringResource(R.string.paywall_privacy_link))
        }
    }
}

private fun openLink(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, url.toUri()).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}
