package com.truckerload.presentation.components

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.truckerload.R
import com.truckerload.domain.model.Stop
import com.truckerload.domain.model.StopType
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.screens.detail.isDuplicateStopCode

/** Address for a maps search: the full street address, else "city, state zip"; null when nothing is known. */
internal fun stopNavigationQuery(stop: Stop): String? {
    stop.fullAddress.trim().takeIf { it.isNotEmpty() }?.let { return it }
    val region = listOf(stop.state.trim(), stop.zip.trim()).filter { it.isNotEmpty() }.joinToString(" ")
    return listOf(stop.city.trim(), region).filter { it.isNotEmpty() }.joinToString(", ").ifEmpty { null }
}

/** Text copied for a stop: header, PU/appointment code, facility and address, one per line. */
internal fun stopCopyText(stop: Stop): String {
    val header = (if (stop.type == StopType.PU) "PU #" else "DEL #") + stop.stopNumber
    val code = stop.puNumber?.trim()?.takeIf { it.isNotEmpty() && !isDuplicateCode(stop, it) }
    val facility = stop.facilityCode?.trim()?.takeIf { it.isNotEmpty() }
    return listOfNotNull(header, code, facility, stopNavigationQuery(stop)).joinToString("\n")
}

private fun isDuplicateCode(stop: Stop, code: String): Boolean = isDuplicateStopCode(stop.type, stop.stopNumber, code)

/** Per-stop Navigate + Copy buttons (48dp touch targets). */
@Composable
internal fun StopActionsRow(stop: Stop) {
    val context = LocalContext.current
    val query = stopNavigationQuery(stop)
    val noMaps = stringResource(R.string.stop_no_maps_app)
    val copied = stringResource(R.string.stop_copied)
    val tall = Modifier.heightIn(min = 48.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (query != null) {
            TextButton(onClick = { openMaps(context, query, noMaps) }, modifier = tall) {
                Icon(AppIcons.Map, contentDescription = null)
                Text(stringResource(R.string.stop_navigate))
            }
        }
        TextButton(onClick = { copyStop(context, stopCopyText(stop), copied) }, modifier = tall) {
            Text(stringResource(R.string.stop_copy))
        }
    }
}

private fun openMaps(context: Context, query: String, noMaps: String) {
    val intent = Intent(Intent.ACTION_VIEW, ("geo:0,0?q=" + Uri.encode(query)).toUri())
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, noMaps, Toast.LENGTH_SHORT).show()
    }
}

private fun copyStop(context: Context, text: String, copied: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("stop", text))
    Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
}
