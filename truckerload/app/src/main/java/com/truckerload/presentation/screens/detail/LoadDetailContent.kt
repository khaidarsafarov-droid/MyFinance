package com.truckerload.presentation.screens.detail

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.data.local.entities.PhotoEntity
import com.truckerload.data.local.entities.ScanEntity
import com.truckerload.domain.model.Load
import com.truckerload.presentation.theme.BentoGlassCard

@Composable
internal fun LoadDetailLoadedContent(
    load: Load,
    photos: List<PhotoEntity>,
    scans: List<ScanEntity>,
    onEditMiles: () -> Unit,
    onEditFinish: () -> Unit,
    onSaveDeadhead: (Double) -> Unit,
    onDisputeChanged: (Load) -> Unit,
    onPhotoClick: (String) -> Unit,
    onCamera: () -> Unit,
    onScanner: () -> Unit,
    onScanClick: (ScanEntity) -> Unit,
    modifier: Modifier = Modifier,
    onCancelLoad: () -> Unit = {},
    onRestoreLoad: () -> Unit = {},
    onImportFile: (Uri, String?) -> Unit = { _, _ -> },
) {
    Column(
        modifier = modifier
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        LoadDetailSummary(load = load)
        if (load.isCancelled) {
            LoadCancelledPanel(
                load = load,
                onEdit = onCancelLoad,
                onRestore = onRestoreLoad,
            )
        }
        LoadDetailActionChips(
            load = load,
            onEditMiles = onEditMiles,
            onEditFinish = onEditFinish,
            onSaveDeadhead = onSaveDeadhead,
            onDisputeChanged = onDisputeChanged,
            onCancelLoad = onCancelLoad,
        )
        LoadDetailStopsSection(stops = load.stops)
        LoadDetailPenaltiesSection(load = load)
        LoadDetailMediaSection(
            photos = photos,
            scans = scans,
            onPhotoClick = onPhotoClick,
            onCamera = onCamera,
            onScanner = onScanner,
            onScanClick = onScanClick,
        )
        LoadDetailPacketActions(load = load, photos = photos, scans = scans, onImportFile = onImportFile)
        LoadDetailRawMessageCard(rawMessage = load.rawMessage, loadId = load.id)
    }
}

@Composable
private fun LoadDetailRawMessageCard(rawMessage: String, loadId: String) {
    val unspecified = stringResource(R.string.common_not_specified)
    var expanded by rememberSaveable(loadId) { mutableStateOf(false) }
    val truncated = rawMessage.length > RAW_MESSAGE_PREVIEW_CHARS
    val body = when {
        rawMessage.isBlank() -> unspecified
        expanded || !truncated -> rawMessage
        else -> rawMessage.take(RAW_MESSAGE_PREVIEW_CHARS)
    }
    BentoGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                stringResource(R.string.load_raw_message),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // GB-137 area 2 #13: confirmation numbers and gate codes can be copied from the source text.
            SelectionContainer {
                Text(
                    body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            if (truncated) {
                TextButton(onClick = { expanded = !expanded }) {
                    Text(
                        stringResource(
                            if (expanded) R.string.load_detail_show_less else R.string.load_detail_show_all,
                        ),
                    )
                }
            }
        }
    }
}

private const val RAW_MESSAGE_PREVIEW_CHARS = 500
