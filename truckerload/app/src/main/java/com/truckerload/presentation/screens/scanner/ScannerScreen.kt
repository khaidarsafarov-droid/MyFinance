package com.truckerload.presentation.screens.scanner

import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.utils.DocumentScannerService
import kotlinx.coroutines.delay
import com.truckerload.presentation.components.TlButton as Button
import com.truckerload.presentation.components.TlOutlinedButton as OutlinedButton

@Composable
fun ScannerFlowScreen(
    onFinished: () -> Unit,
    onOpenGallery: () -> Unit,
    onCameraFallback: () -> Unit = onFinished,
    attachLoadId: String? = null,
    attachTripId: String? = null,
    attachLoadDate: String? = null,
    onCreateEntry: ((String) -> Unit)? = null,
    viewModel: ScannerViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val savedAmounts by viewModel.savedAmounts.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var launchScannerPending by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }

    val scannerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            viewModel.onScanResult(result.data)
        } else {
            viewModel.onScanCancelled()
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(MAX_PICKED_PAGES),
    ) { uris -> viewModel.onPagesPicked(uris) }

    LaunchedEffect(uiState.scanLaunchKey) {
        if (uiState.scanLaunchKey > 0) launchScannerPending = true
    }

    LaunchedEffect(activity, uiState.scanLaunchKey, launchScannerPending) {
        val request = ScannerLaunchRequest(
            scanLaunchKey = uiState.scanLaunchKey,
            launchScannerPending = launchScannerPending,
            hasPendingScan = uiState.pendingScan != null,
            isProcessing = uiState.isProcessing,
            autoAttachedAndDone = uiState.autoAttachedAndDone,
        )
        if (!shouldLaunchDocumentScanner(request)) return@LaunchedEffect
        val addingAnother = launchScannerPending
        if (addingAnother) launchScannerPending = false
        launchDocumentScanner(
            activity = activity,
            context = context,
            sessionEmpty = uiState.sessionScans.isEmpty(),
            scannerLauncher = scannerLauncher,
            onStartFailed = viewModel::onScanStartFailed,
        )
    }

    LaunchedEffect(uiState.errorKey) {
        when (uiState.errorKey) {
            "scan_cancelled" -> {
                snackbarHostState.showSnackbar(context.getString(R.string.scan_cancelled))
                delay(1200)
                onFinished()
            }

            "scan_error" -> {
                snackbarHostState.showSnackbar(context.getString(R.string.scan_error))
                viewModel.clearError()
            }

            "scan_error_keep" -> {
                snackbarHostState.showSnackbar(context.getString(R.string.scan_error))
                viewModel.clearError()
            }

            "share_failed" -> {
                snackbarHostState.showSnackbar(context.getString(R.string.scan_share_failed))
                viewModel.clearError()
            }

            else -> Unit
        }
    }

    LaunchedEffect(uiState.statusMessage, uiState.autoAttachedAndDone) {
        when {
            uiState.statusMessage == "scan_success" -> {
                snackbarHostState.showSnackbar(
                    context.getString(
                        if (viewModel.isAttachedToLoad) {
                            R.string.scan_attached_to_load
                        } else {
                            R.string.scan_success
                        },
                    ),
                )
                // clearPendingScan() already clears statusMessage — do not clearStatus()
                // first or this effect restarts and cancels clearPendingScan/onFinished
                // (infinite "scan_attaching" spinner).
                if (uiState.autoAttachedAndDone) {
                    delay(700)
                    viewModel.clearPendingScan()
                    onFinished()
                } else {
                    viewModel.clearStatus()
                }
            }

            uiState.statusMessage?.startsWith("scan_saved_phone:") == true -> {
                val path = uiState.statusMessage.orEmpty().removePrefix("scan_saved_phone:")
                snackbarHostState.showSnackbar(context.getString(R.string.scan_saved_to_phone, path))
                viewModel.clearStatus()
            }
        }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when {
                uiState.isProcessing || (uiState.autoAttachedAndDone && uiState.pendingScan != null) -> {
                    ScannerLoadingScreen(
                        message = stringResource(
                            if (uiState.autoAttachedAndDone) {
                                R.string.scan_attaching
                            } else {
                                R.string.scanning
                            },
                        ),
                    )
                }

                uiState.pendingScan != null -> {
                    val pending = uiState.pendingScan
                    if (pending != null) {
                        ScanResultScreen(
                            pending = pending,
                            sessionCount = uiState.sessionScans.size,
                            isAttachedToLoad = viewModel.isAttachedToLoad,
                            onSaveToApp = viewModel::saveToApp,
                            onSaveToPhone = viewModel::saveToPhone,
                            onShare = {
                                viewModel.saveThenShare { file ->
                                    val started = ShareHelperWrapper.share(context, file)
                                    if (!started) viewModel.onShareUnavailable()
                                }
                            },
                            onAddAnother = viewModel::requestAnotherScan,
                            onOpenGallery = {
                                viewModel.saveThenOpenGallery(onOpenGallery)
                            },
                            onCategoryChange = viewModel::setScanCategory,
                            onRetake = viewModel::retakeLast,
                            savedAmounts = savedAmounts,
                            onCreateEntry = onCreateEntry?.let { open ->
                                { target: ScanEntryHandoff.Target ->
                                    viewModel.saveThenOpenGallery {
                                        val saved = viewModel.uiState.value.pendingScan ?: pending
                                        val route = ScanEntryHandoff.handOff(context, saved, target)
                                        viewModel.clearPendingScan()
                                        open(route)
                                    }
                                }
                            },
                            onBack = {
                                val current = uiState.pendingScan
                                if (current == null || current.savedToDb) {
                                    viewModel.clearPendingScan()
                                    onFinished()
                                } else {
                                    confirmLeave = true
                                }
                            },
                        )
                    }
                }

                activity == null || !DocumentScannerService.isAvailable(context) -> {
                    val gmsUnavailable = activity != null && !DocumentScannerService.isAvailable(context)
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = stringResource(
                                if (gmsUnavailable) R.string.scanner_unavailable else R.string.scan_error,
                            ),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        if (gmsUnavailable) {
                            Text(
                                text = stringResource(R.string.scanner_unavailable_msg),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                            Button(
                                onClick = { DocumentScannerService.openPlayServicesUpdate(context) },
                                modifier = Modifier.padding(top = 16.dp),
                            ) {
                                Text(stringResource(R.string.scanner_update))
                            }
                            Button(
                                onClick = onCameraFallback,
                                modifier = Modifier.padding(top = 8.dp),
                            ) {
                                Text(stringResource(R.string.scanner_camera_fallback))
                            }
                            OutlinedButton(
                                onClick = {
                                    galleryLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                },
                                modifier = Modifier.padding(top = 8.dp),
                            ) {
                                Text(stringResource(R.string.scanner_pick_photos))
                            }
                        }
                        Button(onClick = onFinished, modifier = Modifier.padding(top = 16.dp)) {
                            Text(stringResource(R.string.common_back))
                        }
                    }
                }

                else -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }
        }
    }
    if (confirmLeave) {
        ScanLeaveDialog(
            onSave = {
                confirmLeave = false
                viewModel.saveAndExit()
            },
            onExitWithoutSaving = {
                confirmLeave = false
                viewModel.clearPendingScan()
                onFinished()
            },
            onDismiss = { confirmLeave = false },
        )
    }
}

private const val MAX_PICKED_PAGES = 20

private fun launchDocumentScanner(
    activity: ComponentActivity?,
    context: android.content.Context,
    sessionEmpty: Boolean,
    scannerLauncher: androidx.activity.result.ActivityResultLauncher<androidx.activity.result.IntentSenderRequest>,
    onStartFailed: () -> Unit,
) {
    if (activity == null || !DocumentScannerService.isAvailable(context)) {
        if (sessionEmpty) onStartFailed()
        return
    }
    val scanner = DocumentScannerService(context).createScanner()
    scanner.getStartScanIntent(activity)
        .addOnSuccessListener { intentSender ->
            scannerLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
        }
        .addOnFailureListener {
            if (sessionEmpty) onStartFailed()
        }
}

@Composable
private fun ScannerLoadingScreen(message: String) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator()
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(top = 16.dp),
        )
    }
}

private object ShareHelperWrapper {
    fun share(context: android.content.Context, file: java.io.File): Boolean = try {
        com.truckerload.utils.ShareHelper(context).sharePdf(file)
        true
    } catch (_: android.content.ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        com.truckerload.utils.logFailure("Scanner", "share failed", e)
        false
    }
}
