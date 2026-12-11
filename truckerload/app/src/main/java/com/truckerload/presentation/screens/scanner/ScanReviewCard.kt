package com.truckerload.presentation.screens.scanner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.ingest.ReviewBadge
import com.truckerload.domain.ingest.ReviewField
import com.truckerload.domain.ingest.SavedAmount
import com.truckerload.domain.ingest.ScanReview
import com.truckerload.presentation.theme.LocalTruckColors
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The recognized fields of a scan (unified review, stage 3): the business date first, then the
 * money, each with a badge. Emerald = read from a label, amber = check it, red = not found.
 */
@Composable
fun ScanReviewCard(review: ScanReview, modifier: Modifier = Modifier) {
    val tc = LocalTruckColors.current
    Surface(
        modifier = modifier.fillMaxWidth().testTag("scan_review_card"),
        shape = RoundedCornerShape(16.dp),
        color = tc.SurfaceSecondary,
        border = BorderStroke(1.dp, tc.AccentPrimary.copy(alpha = 0.35f)),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = stringResource(R.string.scan_review_title),
                style = MaterialTheme.typography.titleSmall,
                color = tc.TextPrimary,
            )
            review.fields.filter { it.key != "pickupOnly" }.forEach { field ->
                ReviewRow(label = labelFor(review, field.key), field = field)
            }
            if (review.needsDeliveryConfirm) {
                Text(
                    text = stringResource(R.string.scan_review_confirm_delivery),
                    style = MaterialTheme.typography.bodySmall,
                    color = tc.AccentWarning,
                )
            }
        }
    }
}

/** Amber warning: the same amount is already saved on that day or the day next to it. */
@Composable
fun ScanDuplicateBanner(match: SavedAmount, modifier: Modifier = Modifier) {
    val tc = LocalTruckColors.current
    Surface(
        modifier = modifier.fillMaxWidth().testTag("scan_duplicate_banner"),
        shape = RoundedCornerShape(16.dp),
        color = tc.AccentWarning.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, tc.AccentWarning.copy(alpha = 0.6f)),
    ) {
        Text(
            text = stringResource(
                R.string.scan_duplicate_warning,
                ScanReviewFormat.money(match.totalCents),
                ScanReviewFormat.value("date", match.date),
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = tc.TextPrimary,
            modifier = Modifier.padding(14.dp),
        )
    }
}

@Composable
private fun ReviewRow(label: String, field: ReviewField) {
    val tc = LocalTruckColors.current
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.bodySmall, color = tc.TextSecondary)
            Text(
                text = field.value?.let { ScanReviewFormat.value(field.key, it) } ?: "—",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = tc.TextPrimary,
            )
        }
        BadgePill(field.badge)
    }
}

@Composable
private fun BadgePill(badge: ReviewBadge) {
    val tc = LocalTruckColors.current
    val (text, color) = when (badge) {
        ReviewBadge.CONFIRMED -> stringResource(R.string.scan_badge_confirmed) to tc.AccentProfit
        ReviewBadge.CHECK -> stringResource(R.string.scan_badge_check) to tc.AccentWarning
        ReviewBadge.MISSING -> stringResource(R.string.scan_badge_missing) to tc.AccentExpense
    }
    Pill(text, color)
}

@Composable
private fun Pill(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(percent = PILL_PERCENT),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.6f)),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

private const val PILL_PERCENT = 50

@Composable
private fun labelFor(review: ScanReview, key: String): String = when (key) {
    "date", "weekEndDate" -> when (review.dateRole) {
        "fill_date" -> stringResource(R.string.scan_review_fill_date)
        "week_ending" -> stringResource(R.string.scan_review_week_ending)
        else -> stringResource(R.string.scan_review_delivery_date)
    }

    "totalCents" -> stringResource(R.string.scan_review_total)

    "gallonsMilli" -> stringResource(R.string.scan_review_gallons)

    "ppgMilli" -> stringResource(R.string.scan_review_ppg)

    "grossCents" -> stringResource(R.string.scan_review_gross)

    "netCents" -> stringResource(R.string.scan_review_net)

    else -> key
}

/** US display of engine values: `$438.02`, `112.345`, `$3.899`, `Dec 9, 2026`. */
internal object ScanReviewFormat {
    private val dateFormat = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)

    fun value(key: String, raw: String): String = when {
        key.endsWith("Cents") -> raw.toLongOrNull()?.let(::money) ?: raw
        key == "gallonsMilli" -> raw.toLongOrNull()?.let { thousandths(it) } ?: raw
        key == "ppgMilli" -> raw.toLongOrNull()?.let { "$" + thousandths(it) } ?: raw
        key == "date" || key == "weekEndDate" -> date(raw)
        else -> raw
    }

    private fun date(raw: String): String = runCatching { LocalDate.parse(raw).format(dateFormat) }.getOrDefault(raw)

    fun money(cents: Long): String = String.format(Locale.US, "$%,d.%02d", cents / CENTS, cents % CENTS)

    private fun thousandths(value: Long): String = String.format(Locale.US, "%d.%03d", value / MILLI, value % MILLI)

    private const val CENTS = 100
    private const val MILLI = 1000
}
