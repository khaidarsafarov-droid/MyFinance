package com.truckerload.presentation.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.presentation.utils.adaptiveHorizontalPadding

/** The compact toggle appears once the journal has more than this many loads. */
internal const val COMPACT_TOGGLE_MIN_LOADS = 20

/** "Compact cards" toggle shown above the list for long journals. */
@Composable
internal fun HomeCompactToggle(compact: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = adaptiveHorizontalPadding()),
        horizontalArrangement = Arrangement.End,
    ) {
        FilterChip(
            selected = compact,
            onClick = onToggle,
            label = { Text(stringResource(R.string.home_compact_cards)) },
        )
    }
}
