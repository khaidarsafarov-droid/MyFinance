@file:Suppress("ktlint")

package com.truckerload.presentation.screens.diesel

import androidx.compose.foundation.clickable
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.model.Diesel
import com.truckerload.presentation.theme.AppTypography
import com.truckerload.presentation.theme.BentoGlassCard
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.domain.units.DisplayUnits
import com.truckerload.presentation.utils.MoneyFormat
import com.truckerload.utils.formatDateForDisplay

@Composable
fun DieselFillCard(
    diesel: Diesel,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val tc = LocalTruckColors.current
    val locale = LocalLocale.current.platformLocale
    BentoGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier
                        .minimumInteractiveComponentSize()
                        .clickable(role = Role.Button, onClick = onClick)
                } else {
                    Modifier
                },
            ),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = formatDateForDisplay(diesel.addedAt, locale),
                    style = MaterialTheme.typography.titleSmall,
                    color = tc.TextPrimary,
                )
                Text(
                    text = MoneyFormat.formatCurrency(diesel.totalAmount, decimals = 2),
                    style = AppTypography.NumbersSmall,
                    color = tc.TextPrimary,
                )
            }
            Text(
                text = diesel.location?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.diesel_location_unknown),
                style = MaterialTheme.typography.bodyMedium,
                color = tc.TextSecondary,
            )
            Text(
                text = dieselCardMeta(diesel),
                style = MaterialTheme.typography.bodySmall,
                color = tc.TextSecondary,
            )
        }
    }
}

@Composable
private fun dieselCardMeta(diesel: Diesel): String =
    DieselFillCardMetaFormatter.format(
        diesel = diesel,
        withDiscountFormat = stringResource(
            if (DisplayUnits.isMetric) {
                R.string.diesel_card_meta_with_discount_km
            } else {
                R.string.diesel_card_meta_with_discount
            },
        ),
        listOnlyFormat = stringResource(
            if (DisplayUnits.isMetric) {
                R.string.diesel_card_meta_list_only_km
            } else {
                R.string.diesel_card_meta_list_only
            },
        ),
        savedSuffixFormat = stringResource(R.string.diesel_card_meta_saved_suffix),
        formatSavedAmount = { MoneyFormat.formatCurrency(it, decimals = 2) },
        locale = LocalLocale.current.platformLocale,
        gallonsUnit = stringResource(R.string.add_diesel_gallons),
        litersUnit = stringResource(R.string.add_diesel_gallons_km),
    )
