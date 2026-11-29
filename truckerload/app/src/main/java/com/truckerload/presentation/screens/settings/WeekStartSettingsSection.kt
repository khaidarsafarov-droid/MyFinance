@file:Suppress("ktlint")

package com.truckerload.presentation.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.truckerload.R
import com.truckerload.domain.week.WeekStartDay
import com.truckerload.presentation.theme.AppFilterChip
import com.truckerload.presentation.theme.BentoGlassSection
import com.truckerload.presentation.theme.LocalTruckColors
import java.text.DateFormatSymbols

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WeekStartSettingsSection(loadsStart: WeekStartDay, dieselStart: WeekStartDay, modifier: Modifier = Modifier) {
    val prefs: SettingsPreferencesViewModel = hiltViewModel()
    val locale = LocalLocale.current.platformLocale
    val labels = remember(locale) {
        val names = DateFormatSymbols(locale).shortWeekdays
        WeekStartDay.entries.associateWith { day ->
            names.getOrNull(day.calendarDay).orEmpty().replace(".", "").ifBlank { day.name }
        }
    }
    var pendingChange by remember { mutableStateOf<Pair<Boolean, WeekStartDay>?>(null) }

    BentoGlassSection(
        title = stringResource(R.string.settings_week_start_title),
        subtitle = stringResource(R.string.settings_week_start_desc),
        modifier = modifier,
    ) {
        WeekStartChipRow(
            title = stringResource(R.string.settings_week_start_loads),
            selected = loadsStart,
            labels = labels,
            onSelect = { day ->
                if (day == loadsStart) return@WeekStartChipRow
                pendingChange = true to day
            },
        )
        WeekStartChipRow(
            title = stringResource(R.string.settings_week_start_diesel),
            selected = dieselStart,
            labels = labels,
            onSelect = { day ->
                if (day == dieselStart) return@WeekStartChipRow
                pendingChange = false to day
            },
        )
    }

    pendingChange?.let { (forLoads, day) ->
        AlertDialog(
            onDismissRequest = { pendingChange = null },
            title = { Text(stringResource(R.string.settings_week_start_recalc_title)) },
            text = { Text(stringResource(R.string.settings_week_start_recalc_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (forLoads) prefs.setLoadsWeekStart(day) else prefs.setDieselWeekStart(day)
                        pendingChange = null
                    },
                ) { Text(stringResource(R.string.settings_week_start_recalc_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingChange = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeekStartChipRow(title: String, selected: WeekStartDay, labels: Map<WeekStartDay, String>, onSelect: (WeekStartDay) -> Unit) {
    val tc = LocalTruckColors.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = tc.TextPrimary,
            modifier = Modifier.padding(top = 4.dp),
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            WeekStartDay.entries.forEach { day ->
                AppFilterChip(
                    selected = selected == day,
                    onClick = { onSelect(day) },
                    label = {
                        Text(
                            labels[day].orEmpty(),
                            maxLines = 1,
                            softWrap = false,
                        )
                    },
                )
            }
        }
    }
}
