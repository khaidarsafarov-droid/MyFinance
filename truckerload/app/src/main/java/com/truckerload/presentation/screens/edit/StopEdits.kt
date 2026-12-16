package com.truckerload.presentation.screens.edit

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.truckerload.R
import com.truckerload.domain.model.Stop
import com.truckerload.domain.model.StopType
import com.truckerload.presentation.screens.add.StopTypeToggle
import com.truckerload.presentation.theme.BentoGlassTheme

/**
 * Edits the stops between the first pickup and the final delivery (GB-137 area 1 #11): address text and
 * the PU / DEL switch. The end points stay tied to Point A / Point B.
 */
internal object StopEdits {
    fun isMiddle(stops: List<Stop>, index: Int): Boolean = index in 1 until stops.lastIndex

    fun setAddress(stops: List<Stop>, index: Int, text: String): List<Stop> {
        if (!isMiddle(stops, index)) return stops
        return stops.mapIndexed { i, stop -> if (i == index) stop.copy(fullAddress = text) else stop }
    }

    fun toggleType(stops: List<Stop>, index: Int): List<Stop> {
        if (!isMiddle(stops, index)) return stops
        val flipped = stops.mapIndexed { i, stop ->
            if (i != index) stop else stop.copy(type = if (stop.type == StopType.PU) StopType.DEL else StopType.PU)
        }
        return renumber(flipped)
    }

    /** PU #1, PU #2 … and DEL #1, DEL #2 … in stop order. */
    fun renumber(stops: List<Stop>): List<Stop> {
        var pickups = 0
        var drops = 0
        return stops.map { stop ->
            if (stop.type == StopType.PU) stop.copy(stopNumber = ++pickups) else stop.copy(stopNumber = ++drops)
        }
    }

    fun signature(stops: List<Stop>): String = stops.joinToString(";") { it.type.name + ":" + it.fullAddress }
}

@Composable
internal fun EditStopsSection(stops: List<Stop>, onEdit: (List<Stop>) -> Unit, colors: TextFieldColors) {
    if (stops.size < MIN_STOPS_WITH_MIDDLE) return
    Text(
        stringResource(R.string.edit_load_middle_stops),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    stops.forEachIndexed { index, stop ->
        if (StopEdits.isMiddle(stops, index)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = stop.fullAddress,
                    onValueChange = { onEdit(StopEdits.setAddress(stops, index, it)) },
                    label = { Text(stringResource(R.string.edit_load_stop_address, index + 1)) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    shape = RoundedCornerShape(BentoGlassTheme.CellRadius),
                    colors = colors,
                )
                StopTypeToggle(stop.type, (index + 1).toString()) { onEdit(StopEdits.toggleType(stops, index)) }
            }
        }
    }
}

private const val MIN_STOPS_WITH_MIDDLE = 3
