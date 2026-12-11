package com.truckerload.presentation.screens.maintenance

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.truckerload.R
import com.truckerload.domain.maintenance.MaintenanceVisit
import com.truckerload.domain.maintenance.MaintenanceVisits
import com.truckerload.domain.money.sum
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.BentoGlassCard
import com.truckerload.presentation.theme.LocalTruckColors
import java.io.File
import com.truckerload.presentation.components.TlOutlinedButton as OutlinedButton

/**
 * Full-screen detail of one service: shop, date, total, odometer and "+N mi since previous
 * service", line items with prices, photo gallery (opens the full-screen viewer), Edit, Delete.
 */
@Composable
internal fun VisitDetailScreen(
    visit: MaintenanceVisit,
    allVisits: List<MaintenanceVisit>,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onAddPhoto: () -> Unit,
    onOpenPhoto: (String) -> Unit,
) {
    val tc = LocalTruckColors.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(tc.Background)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Row(modifier = Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        AppIcons.ChevronLeft,
                        contentDescription = stringResource(R.string.common_close),
                        tint = tc.TextPrimary,
                    )
                }
                Text(
                    stringResource(R.string.maintenance_detail_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = tc.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onEdit) {
                    Icon(
                        AppIcons.Edit,
                        contentDescription = stringResource(R.string.common_edit),
                        tint = tc.AccentPrimary,
                    )
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DetailBody(visit, allVisits, onAddPhoto, onOpenPhoto)
                OutlinedButton(onClick = onDelete, modifier = Modifier.fillMaxWidth()) {
                    Icon(AppIcons.Delete, contentDescription = null, tint = tc.AccentExpense)
                    Text(stringResource(R.string.maintenance_delete_service), color = tc.AccentExpense)
                }
            }
        }
    }
}

@Suppress("LongMethod")
@Composable
private fun DetailBody(
    visit: MaintenanceVisit,
    allVisits: List<MaintenanceVisit>,
    onAddPhoto: () -> Unit,
    onOpenPhoto: (String) -> Unit,
) {
    val tc = LocalTruckColors.current
    val total = visit.lines.map { it.amount }.sum()
    Text(visitTitle(visit), style = MaterialTheme.typography.headlineSmall, color = tc.TextPrimary)
    Text(
        listOf(visit.serviceDate, categoryLabel(visit.category)).joinToString(" · "),
        style = MaterialTheme.typography.bodyMedium,
        color = tc.TextSecondary,
    )
    BentoGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Label(stringResource(R.string.maintenance_detail_total))
            Text(
                formatArchiveLineAmount(total),
                style = MaterialTheme.typography.headlineSmall,
                color = tc.AccentExpense,
            )
            Label(stringResource(R.string.maintenance_detail_odometer))
            val odo = visit.odometer
            if (odo == null) {
                Text(stringResource(R.string.maintenance_detail_no_odometer), color = tc.TextSecondary)
            } else {
                Text(distanceText(odo), style = MaterialTheme.typography.titleMedium, color = tc.TextPrimary)
                MaintenanceVisits.milesSincePrevious(visit, allVisits)?.let { delta ->
                    Text(
                        stringResource(R.string.maintenance_since_previous, distanceText(delta)),
                        style = MaterialTheme.typography.bodySmall,
                        color = tc.AccentPrimary,
                    )
                }
            }
        }
    }
    Label(stringResource(R.string.maintenance_detail_items))
    BentoGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            visit.lines.forEach { line ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(line.description, color = tc.TextPrimary, modifier = Modifier.weight(1f))
                    Text(formatArchiveLineAmount(line.amount), color = tc.TextPrimary)
                }
            }
        }
    }
    Label(stringResource(R.string.maintenance_detail_photos, visit.photos.size))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(visit.photos, key = { _, photo -> photo.path }) { index, photo ->
            AsyncImage(
                model = File(photo.path),
                contentDescription = stringResource(R.string.maintenance_photo_thumb, index + 1),
                modifier = Modifier
                    .size(96.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .clickable { onOpenPhoto(photo.path) },
                contentScale = ContentScale.Crop,
            )
        }
        item(key = "add") {
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .border(1.dp, tc.AccentPrimary, MaterialTheme.shapes.medium)
                    .clickable(onClick = onAddPhoto),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    AppIcons.CameraAlt,
                    contentDescription = stringResource(R.string.maintenance_add_photos),
                    tint = tc.AccentPrimary,
                )
            }
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelMedium, color = LocalTruckColors.current.TextSecondary)
}
