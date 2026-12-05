package com.truckerload.share

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.domain.share.ImportDestination
import java.io.File

/**
 * Delivers a staged share to the screen that already imports that type, once.
 */
@Composable
internal fun SharedImportHandoff(
    destination: ImportDestination,
    onImport: (Uri, String?) -> Unit,
) {
    val context = LocalContext.current
    val pending = PendingSharedImportStore.flow.collectAsStateWithLifecycle().value
    LaunchedEffect(pending?.token, destination) {
        deliverSharedImport(context, pending, destination, onImport)
    }
}

private fun deliverSharedImport(
    context: android.content.Context,
    pending: PendingSharedImport?,
    destination: ImportDestination,
    onImport: (Uri, String?) -> Unit,
) {
    val taken = pending
        ?.takeIf { it.destination == destination }
        ?.let { PendingSharedImportStore.consume(context, destination) }
    val file = taken?.path?.let { File(it) }?.takeIf { it.isFile }
    if (taken != null && file != null) {
        onImport(SharedImportFiles.contentUri(context, file), taken.mime)
    }
}
