package com.truckerload.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.model.Stop
import com.truckerload.domain.model.StopType
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.screens.detail.isDuplicateStopCode
import com.truckerload.presentation.screens.detail.stopCityLine
import com.truckerload.presentation.screens.detail.stopDisplayOrUnspecified
import com.truckerload.presentation.screens.detail.stopScheduleLine
import com.truckerload.presentation.screens.detail.stopStreetLine

@Composable
fun StopTimeline(stops: List<Stop>, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        val unspecified = stringResource(R.string.common_not_specified)
        stops.forEach { stop ->
            StopTimelineEntry(stop = stop, unspecified = unspecified)
        }
    }
}

@Composable
private fun StopTimelineEntry(stop: Stop, unspecified: String) {
    val isPu = stop.type == StopType.PU
    Column(modifier = Modifier.padding(vertical = 8.dp)) {
        Text(
            text = if (isPu) "PU #${stop.stopNumber}" else "DEL #${stop.stopNumber}",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        StopCodeLine(stop)
        stop.note?.takeIf { it.isNotBlank() }?.let { note ->
            Text(
                note,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        StopScheduleLine(stop = stop, unspecified = unspecified)
        Text(
            stopDisplayOrUnspecified(stop.facilityCode, unspecified),
            style = MaterialTheme.typography.labelMedium,
        )
        StopAddressLines(stop = stop, unspecified = unspecified)
        StopActionsRow(stop)
    }
}

@Composable
private fun StopCodeLine(stop: Stop) {
    val extraCode = stop.puNumber?.takeIf { code ->
        code.isNotBlank() && !isDuplicateStopCode(stop.type, stop.stopNumber, code)
    } ?: return
    Text(
        extraCode,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun StopScheduleLine(stop: Stop, unspecified: String) {
    Row(
        modifier = Modifier.padding(top = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = AppIcons.Schedule,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
        Text(
            stopScheduleLine(stop.scheduledTime, stop.timezone, unspecified),
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

@Composable
private fun StopAddressLines(stop: Stop, unspecified: String) {
    val cityLine = stopCityLine(stop.city, stop.state, stop.zip, unspecified)
    val street = stopStreetLine(stop.fullAddress, cityLine)
    if (street != null) {
        Text(street, style = MaterialTheme.typography.bodyMedium)
    } else if (stop.fullAddress.isBlank()) {
        Text(stopDisplayOrUnspecified(stop.fullAddress, unspecified), style = MaterialTheme.typography.bodyMedium)
    }
    Text(
        cityLine,
        style = MaterialTheme.typography.bodyMedium,
    )
}
