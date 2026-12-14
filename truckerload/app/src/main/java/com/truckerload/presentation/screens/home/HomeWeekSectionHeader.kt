package com.truckerload.presentation.screens.home

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.utils.adaptiveHorizontalPadding
import java.text.NumberFormat
import java.util.Locale

/** "Dec 4 - Dec 10 · 3 loads · 1,005 mi · $3,255" section header for week grouping. */
@Suppress("MaxLineLength")
@Composable
internal fun WeekSectionHeader(group: WeekGroup) {
    val tc = LocalTruckColors.current
    val locale = LocalLocale.current.platformLocale
    val range = HomeWeekGrouping.rangeLabel(group.weekStart, group.weekEnd, locale)
    val loads = pluralStringResource(R.plurals.home_week_group_loads, group.loadCount, group.loadCount)
    val miles = NumberFormat.getIntegerInstance(locale).format(group.totalMiles.toLong())
    val money = NumberFormat.getCurrencyInstance(Locale.US).apply { maximumFractionDigits = 0 }
        .format(group.totalRate)
    val text = listOf(range, loads, "$miles " + stringResource(R.string.unit_mi), money).filter { it.isNotBlank() }.joinToString(" · ")
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = tc.TextSecondary,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 4.dp, start = adaptiveHorizontalPadding())
            .semantics { heading() },
    )
}
