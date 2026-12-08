package com.truckerload.presentation.screens.scanner

/** Inputs for [shouldLaunchDocumentScanner]. */
internal data class ScannerLaunchRequest(
    val scanLaunchKey: Int,
    val launchScannerPending: Boolean,
    val hasPendingScan: Boolean,
    val isProcessing: Boolean,
    val autoAttachedAndDone: Boolean,
)

internal fun shouldLaunchDocumentScanner(request: ScannerLaunchRequest): Boolean {
    val blocked = request.autoAttachedAndDone || request.isProcessing
    val addingAnother = request.launchScannerPending && request.scanLaunchKey > 0
    val initial = request.scanLaunchKey == 0 && !request.hasPendingScan
    return !blocked && (addingAnother || initial)
}
