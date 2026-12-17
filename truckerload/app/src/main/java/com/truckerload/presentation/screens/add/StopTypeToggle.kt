package com.truckerload.presentation.screens.add

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.model.Load
import com.truckerload.domain.model.StopType

/** PU / DEL switch next to a route point, so a load with two pickups can be entered (GB-137 area 1 #11). */
@Composable
internal fun StopTypeToggle(type: StopType, letter: String, onToggle: () -> Unit) {
    val description = stringResource(R.string.add_load_stop_type_toggle, letter)
    TextButton(
        onClick = onToggle,
        modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = description },
    ) {
        Text(stringResource(if (type == StopType.PU) R.string.add_load_stop_pu else R.string.add_load_stop_del))
    }
}

/** Stop types chosen on the form, in stop order; ignored when they do not line up with the saved stops. */
internal fun Load.withStopTypes(types: List<StopType>): Load {
    if (types.size != stops.size || types.isEmpty()) return this
    val typed = stops.mapIndexed { i, stop -> stop.copy(type = types[i]) }
    val pickups = typed.count { it.type == StopType.PU }
    return copy(stops = typed, puCount = pickups, delCount = typed.size - pickups)
}
