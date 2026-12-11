package com.truckerload.presentation.screens.camera
import android.Manifest
import android.content.pm.PackageManager
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.domain.premium.PremiumFeature
import com.truckerload.presentation.components.CameraPermissionDeniedPanel
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.premium.PremiumPaywallOverlay
import com.truckerload.presentation.premium.rememberPremiumAccess
import com.truckerload.presentation.theme.BentoGlassTheme
import com.truckerload.presentation.theme.LocalSemantics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.Executors
import com.truckerload.presentation.components.TlButton as Button
import com.truckerload.presentation.components.TlTextButton as TextButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Suppress("LongMethod")
fun CameraScreen(sessionCount: Int, onOpenBatch: () -> Unit, onBack: () -> Unit, viewModel: CameraViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        hasCameraPermission = grants[Manifest.permission.CAMERA] == true
        hasLocationPermission =
            grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
    }

    // Location is only needed for the Premium GPS stamp; free photos ask for the camera only.
    val proofStamp by rememberPremiumAccess().status.collectAsStateWithLifecycle()
    val stampUnlocked = proofStamp.allows(PremiumFeature.CAMERA)
    var stampPaywall by remember { mutableStateOf(false) }
    LaunchedEffect(stampUnlocked) {
        val wantLocation = stampUnlocked && !hasLocationPermission
        if (!hasCameraPermission || wantLocation) {
            permissionLauncher.launch(CameraPermissions.request(stampUnlocked))
        }
    }
    if (stampPaywall) {
        PremiumPaywallOverlay(PremiumFeature.CAMERA, onDismiss = { stampPaywall = false })
    }

    // Seed with current size so remounting after batch review does not re-toast old photos.
    var lastNotifiedCount by remember { mutableStateOf(uiState.sessionPhotos.size) }
    LaunchedEffect(uiState.sessionPhotos.size) {
        val count = uiState.sessionPhotos.size
        if (count < lastNotifiedCount) {
            lastNotifiedCount = count
        }
        if (count > lastNotifiedCount) {
            snackbarHostState.showSnackbar(
                context.getString(R.string.camera_photo_added, count),
            )
            lastNotifiedCount = count
        }
    }

    LaunchedEffect(uiState.errorMessage) {
        val code = uiState.errorMessage ?: return@LaunchedEffect
        val msg = when (code) {
            "decode_failed" -> context.getString(R.string.photo_decode_error)
            "busy" -> context.getString(R.string.camera_busy)
            "camera_bind_failed" -> context.getString(R.string.camera_bind_error)
            else -> context.getString(R.string.photo_save_error)
        }
        snackbarHostState.showSnackbar(msg)
        viewModel.clearError()
    }

    val imageCapture = remember { ImageCapture.Builder().build() }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val ioScope = rememberCoroutineScope()
    val previewViewHolder = remember { mutableStateOf<PreviewView?>(null) }
    var captureInFlight by remember { mutableStateOf(false) }
    var flashMode by remember { mutableStateOf(CameraFlashMode.OFF) }

    LaunchedEffect(flashMode) {
        imageCapture.flashMode = flashMode.toImageCaptureMode()
    }

    DisposableEffect(previewViewHolder.value, hasCameraPermission, lifecycleOwner) {
        val previewView = previewViewHolder.value
        if (previewView == null || !hasCameraPermission) {
            return@DisposableEffect onDispose { }
        }
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val mainExecutor = ContextCompat.getMainExecutor(context)
        var cameraProvider: ProcessCameraProvider? = null
        var disposed = false
        cameraProviderFuture.addListener({
            if (disposed) return@addListener
            try {
                val provider = cameraProviderFuture.get()
                if (disposed) {
                    provider.unbindAll()
                    return@addListener
                }
                cameraProvider = provider
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                provider.unbindAll()
                provider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    imageCapture,
                )
            } catch (_: IllegalArgumentException) {
                if (!disposed) viewModel.onCaptureError("camera_bind_failed")
            } catch (e: CancellationException) {
                throw e
            } catch (_: IllegalStateException) {
                if (!disposed) viewModel.onCaptureError("camera_bind_failed")
            } catch (e: java.util.concurrent.ExecutionException) {
                com.truckerload.utils.logFailure("Camera", "bind failed", e)
                if (!disposed) viewModel.onCaptureError("camera_bind_failed")
            }
        }, mainExecutor)
        onDispose {
            disposed = true
            cameraProvider?.unbindAll()
            if (cameraProviderFuture.isDone) {
                runCatching { cameraProviderFuture.get().unbindAll() }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { cameraExecutor.shutdown() }
    }

    var leaveConfirm by remember { mutableStateOf(false) }
    fun requestLeave() {
        if (sessionCount > 0) leaveConfirm = true else onBack()
    }
    BackHandler { requestLeave() }
    if (leaveConfirm) {
        AlertDialog(
            onDismissRequest = { leaveConfirm = false },
            title = { Text(stringResource(R.string.camera_leave_session_title)) },
            text = { Text(stringResource(R.string.camera_leave_session_body)) },
            confirmButton = {
                TextButton(onClick = {
                    leaveConfirm = false
                    onBack()
                }) {
                    Text(stringResource(R.string.common_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { leaveConfirm = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }

    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Black,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.take_photo)) },
                navigationIcon = {
                    IconButton(onClick = { requestLeave() }) {
                        Icon(AppIcons.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                },
                actions = {
                    if (sessionCount > 0) {
                        TextButton(onClick = onOpenBatch) {
                            Text(stringResource(R.string.camera_finish_batch, sessionCount))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.45f),
                    titleContentColor = androidx.compose.ui.graphics.Color.White,
                    navigationIconContentColor = androidx.compose.ui.graphics.Color.White,
                    actionIconContentColor = androidx.compose.ui.graphics.Color.White,
                ),
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(BentoGlassTheme.ScreenBackground),
        ) {
            if (!hasCameraPermission) {
                CameraPermissionDeniedPanel(
                    onContinueWithoutPhoto = onBack,
                    modifier = Modifier.align(Alignment.Center),
                )
            } else {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            previewViewHolder.value = this
                        }
                    },
                )

                CameraFlashButton(
                    mode = flashMode,
                    onCycle = { flashMode = flashMode.next() },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(16.dp),
                )

                if (!stampUnlocked) {
                    Text(
                        text = stringResource(R.string.camera_proof_stamp_teaser),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 88.dp)
                            .background(
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                CircleShape,
                            )
                            .clickable { stampPaywall = true }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                } else if (!hasLocationPermission) {
                    Text(
                        text = stringResource(R.string.camera_continue_without_gps),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 88.dp)
                            .background(
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                CircleShape,
                            )
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }

                val shutterCd = stringResource(R.string.camera_shutter_cd)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 28.dp)
                        .size(76.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.35f))
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onPrimary)
                        .semantics { contentDescription = shutterCd }
                        .clickable(
                            enabled = !captureInFlight && !uiState.isProcessing,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                if (captureInFlight || uiState.isProcessing) return@clickable
                                captureInFlight = true
                                val photoFile = File(
                                    context.cacheDir,
                                    "capture_${System.currentTimeMillis()}.jpg",
                                )
                                val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile).build()
                                val mainExecutor = ContextCompat.getMainExecutor(context)
                                imageCapture.takePicture(
                                    outputOptions,
                                    cameraExecutor,
                                    object : ImageCapture.OnImageSavedCallback {
                                        override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                                            // Compose state + ViewModel entry must run on main.
                                            mainExecutor.execute {
                                                viewModel.processCapturedImage(photoFile)
                                                captureInFlight = false
                                            }
                                        }

                                        override fun onError(exception: ImageCaptureException) {
                                            mainExecutor.execute {
                                                ioScope.launch(Dispatchers.IO) { photoFile.delete() }
                                                viewModel.onCaptureError("capture_failed")
                                                captureInFlight = false
                                            }
                                        }
                                    },
                                )
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
            }
            if (hasCameraPermission && uiState.isProcessing) {
                CameraProcessingScrim()
            }
        }
    }
}

@Composable
private fun CameraProcessingScrim() {
    val semantics = LocalSemantics.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(semantics.mediaScrim.copy(alpha = 0.62f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(space = 12.dp),
        ) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            Text(
                text = stringResource(R.string.common_loading),
                color = semantics.onMedia,
            )
        }
    }
}

/** Camera permission set: location only when the Premium GPS stamp will use it. */
internal object CameraPermissions {
    fun request(proofStamp: Boolean): Array<String> = if (proofStamp) {
        arrayOf(
            Manifest.permission.CAMERA,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        )
    } else {
        arrayOf(Manifest.permission.CAMERA)
    }
}
