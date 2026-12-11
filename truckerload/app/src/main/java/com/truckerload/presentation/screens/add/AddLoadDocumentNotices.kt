package com.truckerload.presentation.screens.add

import android.content.res.Resources
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.presentation.theme.BentoGlassCard
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.utils.dateStringToStartOfDayMillis
import com.truckerload.utils.getCurrentWeekNumberAndYear
import com.truckerload.utils.getWeekNumberAndYearFromTimestamp
import com.truckerload.utils.getWeekRange
import com.truckerload.presentation.components.TlOutlinedButton as OutlinedButton

/**
 * Top-bar week chip. On the form tabs it follows the load's (delivery) date, so a load that
 * delivers next week says so instead of showing the current week.
 */
internal fun addLoadWeekChip(resources: Resources, state: AddLoadUiState): String {
    val current = getCurrentWeekNumberAndYear()
    val dateMillis = state.manual.date
        .takeIf { state.mode != AddLoadInputMode.PASTE && it.length >= ISO_DATE_LENGTH }
        ?.let { dateStringToStartOfDayMillis(it.take(ISO_DATE_LENGTH)) }
    val (week, year) = dateMillis?.let { getWeekNumberAndYearFromTimestamp(it) } ?: current
    val (_, _, label) = getWeekRange(week, year)
    val start = label.substringBefore(",").trim()
    return if (week to year == current) {
        resources.getString(R.string.home_week_chip, week, start)
    } else {
        resources.getString(R.string.add_load_counts_in_week, week, start)
    }
}

private const val ISO_DATE_LENGTH = 10

/** The picked file gave no load: no paste card here, just a way out. */
@Composable
internal fun AddLoadDocumentFailure(visible: Boolean, onEnterManually: () -> Unit) {
    if (!visible) return
    OutlinedButton(
        onClick = onEnterManually,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("add_load_enter_manually"),
    ) {
        Text(stringResource(R.string.add_load_enter_manually))
    }
}

/** Amber note when the document had only a pickup date. */
@Composable
internal fun AddLoadPickupOnlyNotice() {
    val tc = LocalTruckColors.current
    BentoGlassCard(modifier = Modifier.fillMaxWidth().testTag("add_load_pickup_only")) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = stringResource(R.string.add_load_pickup_only_date),
                style = MaterialTheme.typography.bodyMedium,
                color = tc.AccentWarning,
            )
        }
    }
}
