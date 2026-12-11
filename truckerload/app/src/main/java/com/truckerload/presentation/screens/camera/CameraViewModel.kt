package com.truckerload.presentation.screens.camera
import android.app.Application
import android.database.sqlite.SQLiteException
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.truckerload.data.premium.PremiumAccess
import com.truckerload.data.repository.LoadRepository
import com.truckerload.data.repository.PhotoRepository
import com.truckerload.domain.model.effectiveFinishDate
import com.truckerload.presentation.utils.decodeSampledBitmap
import com.truckerload.utils.LocationData
import com.truckerload.utils.LocationHelper
import com.truckerload.utils.PhotoManager
import com.truckerload.utils.logFailure
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException
import javax.inject.Inject

data class CapturedPhoto(
    val file: File,
    val locationData: LocationData,
    val timestamp: Long,
    val savedToDb: Boolean = false,
    val dbId: String? = null,
)

data class CameraUiState(
    val isProcessing: Boolean = false,
    val errorMessage: String? = null,
    val sessionPhotos: List<CapturedPhoto> = emptyList(),
    val reviewingBatch: Boolean = false,
    val saveSuccess: Boolean = false,
    /** Trip ID used for watermark / filenames (from load card or latest load). */
    val watermarkTripId: String? = null,
    val confirmDiscardAttached: Boolean = false,
    /** "Discard N unsaved photos?" is showing; Cancel never drops shots silently. */
    val confirmDiscardUnsaved: Boolean = false,
    /** Photo waiting for "Delete / Cancel" in batch review (audit G2-12); survives rotation. */
    val pendingRemovePhoto: CapturedPhoto? = null,
)

/** Resolves which load a camera session should attach to (pure for unit tests). */
data class CameraAttachContext(val loadId: String?, val tripId: String?, val loadDate: String?) {
    companion object {
        fun fromExplicit(attachLoadId: String?, attachTripId: String?, attachLoadDate: String?): CameraAttachContext? {
            if (attachLoadId.isNullOrBlank() && attachTripId.isNullOrBlank()) return null
            return CameraAttachContext(
                loadId = attachLoadId?.takeIf { it.isNotBlank() },
                tripId = attachTripId?.takeIf { it.isNotBlank() },
                loadDate = attachLoadDate?.takeIf { it.isNotBlank() },
            )
        }

        @Suppress("MaxLineLength")
        fun fromLatestLoad(loadId: String?, tripId: String?, loadDate: String?): CameraAttachContext = CameraAttachContext(
            loadId = loadId?.takeIf { it.isNotBlank() },
            tripId = tripId?.takeIf { it.isNotBlank() },
            loadDate = loadDate?.takeIf { it.isNotBlank() },
        )
    }
}

@HiltViewModel
class CameraViewModel @Inject constructor(
    private val app: Application,
    private val photoRepository: PhotoRepository,
    @Suppress("UnusedPrivateProperty")
    private val loadRepository: LoadRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val attachLoadId = savedStateHandle.get<String>("loadId")
        ?.let { Uri.decode(it) }
        ?.takeIf { it.isNotBlank() && it != "_" }
    private val attachTripId = savedStateHandle.get<String>("tripId")
        ?.let { Uri.decode(it) }
        ?.takeIf { it.isNotBlank() && it != "_" }
    private val attachLoadDate = savedStateHandle.get<String>("loadDate")
        ?.let { Uri.decode(it) }
        ?.takeIf { it.isNotBlank() }

    private val locationHelper = LocationHelper(app)
    private val photoManager = PhotoManager(app)
    private val attachContext = CompletableDeferred<CameraAttachContext>()

    @Volatile
    private var resolvedAttach: CameraAttachContext? = null

    private val _uiState = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    val isAttachedToLoad: Boolean
        get() = !(resolvedAttach?.loadId ?: attachLoadId).isNullOrBlank()

    init {
        viewModelScope.launch {
            val ctx = resolveAttachContext()
            resolvedAttach = ctx
            attachContext.complete(ctx)
            _uiState.update { it.copy(watermarkTripId = ctx.tripId) }
        }
    }

    private suspend fun resolveAttachContext(): CameraAttachContext {
        CameraAttachContext.fromExplicit(attachLoadId, attachTripId, attachLoadDate)?.let { return it }
        // Free camera (drawer / Routes.CAMERA): do not stamp another load's Trip ID
        // and do not auto-attach. Widget camera goes through attach_pick → CAMERA_FOR_LOAD.
        return CameraAttachContext.fromLatestLoad(
            loadId = null,
            tripId = null,
            loadDate = null,
        )
    }

    fun onCaptureError(message: String) {
        _uiState.update { it.copy(errorMessage = message, isProcessing = false) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun processCapturedImage(imageFile: File) {
        val previous = _uiState.getAndUpdate { state ->
            if (state.isProcessing) {
                state
            } else {
                state.copy(isProcessing = true, errorMessage = null)
            }
        }
        if (previous.isProcessing) {
            viewModelScope.launch(Dispatchers.IO) { imageFile.delete() }
            _uiState.update { it.copy(errorMessage = "busy") }
            return
        }
        viewModelScope.launch {
            var bitmap: Bitmap? = null
            try {
                val ctx = attachContext.await()
                bitmap = withContext(Dispatchers.Default) { decodeBitmap(imageFile) } ?: run {
                    Log.w(TAG, "Failed to decode captured image: ${imageFile.absolutePath}")
                    _uiState.update {
                        it.copy(isProcessing = false, errorMessage = "decode_failed")
                    }
                    return@launch
                }
                val timestamp = System.currentTimeMillis()
                // Plain photos are free; the GPS + time proof stamp is Premium.
                val proofStamp = withContext(Dispatchers.IO) { PremiumAccess.get(app).isUnlocked() }
                photoManager.proofStamp = proofStamp
                val location = if (proofStamp) proofLocation() else LocationData()
                val decoded = bitmap
                val savedFile = withContext(Dispatchers.IO) {
                    photoManager.savePhoto(
                        bitmap = decoded,
                        locationData = location,
                        timestamp = timestamp,
                        tripId = ctx.tripId,
                        loadDate = ctx.loadDate,
                        watermarkTitle = ctx.tripId,
                    )
                }
                decoded.recycle()
                bitmap = null
                var photo = CapturedPhoto(
                    file = savedFile,
                    locationData = location,
                    timestamp = timestamp,
                )
                if (!ctx.loadId.isNullOrBlank()) {
                    val entity = photoRepository.savePhoto(
                        fileName = photo.file.name,
                        filePath = photo.file.absolutePath,
                        latitude = photo.locationData.latitude ?: 0.0,
                        longitude = photo.locationData.longitude ?: 0.0,
                        city = photo.locationData.city,
                        state = photo.locationData.state,
                        zipCode = photo.locationData.zipCode,
                        timestamp = photo.timestamp,
                        loadId = ctx.loadId,
                    )
                    photo = photo.copy(savedToDb = true, dbId = entity.id)
                }
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        sessionPhotos = it.sessionPhotos + photo,
                        watermarkTripId = ctx.tripId,
                    )
                }
            } catch (e: CancellationException) {
                bitmap?.recycle()
                throw e
            } catch (e: SQLiteException) {
                logFailure(TAG, "Failed to save captured photo", e)
                bitmap?.recycle()
                _uiState.update {
                    it.copy(isProcessing = false, errorMessage = "save_failed")
                }
            } catch (e: IOException) {
                logFailure(TAG, "Failed to save captured photo", e)
                bitmap?.recycle()
                _uiState.update {
                    it.copy(isProcessing = false, errorMessage = "save_failed")
                }
            } catch (e: IllegalArgumentException) {
                logFailure(TAG, "Failed to save captured photo", e)
                bitmap?.recycle()
                _uiState.update {
                    it.copy(isProcessing = false, errorMessage = "save_failed")
                }
            } catch (e: IllegalStateException) {
                logFailure(TAG, "Failed to save captured photo", e)
                bitmap?.recycle()
                _uiState.update {
                    it.copy(isProcessing = false, errorMessage = "save_failed")
                }
            } finally {
                withContext(Dispatchers.IO) { imageFile.delete() }
            }
        }
    }

    fun openBatchReview() {
        if (_uiState.value.sessionPhotos.isNotEmpty()) {
            _uiState.update { it.copy(reviewingBatch = true) }
        }
    }

    fun closeBatchReview() {
        _uiState.update { it.copy(reviewingBatch = false) }
    }

    fun removePhotoAt(index: Int) {
        val photo = _uiState.value.sessionPhotos.getOrNull(index) ?: return
        removePhoto(photo)
    }

    /** One tap on the bin only asks; the photo is kept by itself, not by a shifting index. */
    fun requestRemovePhotoAt(index: Int) {
        val photo = _uiState.value.sessionPhotos.getOrNull(index) ?: return
        _uiState.update { it.copy(pendingRemovePhoto = photo) }
    }

    fun dismissRemovePhoto() {
        _uiState.update { it.copy(pendingRemovePhoto = null) }
    }

    fun confirmRemovePhoto() {
        val photo = _uiState.value.pendingRemovePhoto ?: return
        _uiState.update { it.copy(pendingRemovePhoto = null) }
        removePhoto(photo)
    }

    private fun removePhoto(target: CapturedPhoto) {
        val photos = _uiState.value.sessionPhotos.toMutableList()
        // Match by file: the entry may have been saved (dbId set) while the dialog was open.
        val photo = photos.firstOrNull { it.file == target.file } ?: return
        photos.remove(photo)
        // File I/O off the main thread (Gemini safeguard).
        viewModelScope.launch(Dispatchers.IO) { photo.file.delete() }
        if (photo.savedToDb && photo.dbId != null) {
            viewModelScope.launch { photoRepository.deletePhoto(photo.dbId) }
        }
        _uiState.update {
            it.copy(
                sessionPhotos = photos,
                reviewingBatch = photos.isNotEmpty() && it.reviewingBatch,
            )
        }
    }

    fun requestDiscardSession() {
        val hasAttached = _uiState.value.sessionPhotos.any { it.savedToDb }
        val hasUnsaved = _uiState.value.sessionPhotos.any { !it.savedToDb }
        when {
            hasAttached && isAttachedToLoad -> _uiState.update { it.copy(confirmDiscardAttached = true) }
            hasUnsaved -> _uiState.update { it.copy(confirmDiscardUnsaved = true) }
            else -> discardSession()
        }
    }

    fun dismissDiscardConfirm() {
        _uiState.update { it.copy(confirmDiscardAttached = false, confirmDiscardUnsaved = false) }
    }

    fun confirmDiscardUnsaved() {
        _uiState.update { it.copy(confirmDiscardUnsaved = false) }
        discardSession()
    }

    fun confirmDiscardSession() {
        _uiState.update { it.copy(confirmDiscardAttached = false) }
        discardSession(removeAttached = true)
    }

    fun discardSession(removeAttached: Boolean = false) {
        val photos = _uiState.value.sessionPhotos
        viewModelScope.launch(Dispatchers.IO) {
            photos.forEach { photo ->
                if (!photo.savedToDb || removeAttached) photo.file.delete()
            }
        }
        photos.forEach { photo ->
            if (!photo.savedToDb || removeAttached) {
                if (photo.savedToDb && photo.dbId != null) {
                    viewModelScope.launch { photoRepository.deletePhoto(photo.dbId) }
                }
            }
        }
        _uiState.update { CameraUiState(watermarkTripId = it.watermarkTripId) }
    }

    /** GPS for the proof stamp, but never more than [GPS_TIMEOUT_MS]: a dead zone must not freeze capture. */
    private suspend fun proofLocation(): LocationData {
        val fix = viewModelScope.async(Dispatchers.IO) { locationHelper.getCurrentLocation() }
        val found = withTimeoutOrNull(GPS_TIMEOUT_MS) { fix.await() }
        if (found == null) fix.cancel()
        return found ?: LocationData()
    }

    private fun markSaved(file: java.io.File, dbId: String) {
        _uiState.update { state ->
            state.copy(
                sessionPhotos = state.sessionPhotos.map {
                    if (it.file == file) it.copy(savedToDb = true, dbId = dbId) else it
                },
            )
        }
    }

    fun finishSession() {
        _uiState.update { CameraUiState(watermarkTripId = it.watermarkTripId) }
    }

    fun persistAllPhotos() {
        val state = _uiState.value
        val photos = state.sessionPhotos
        if (photos.isEmpty() || state.isProcessing) return
        if (photos.all { it.savedToDb }) {
            _uiState.update { it.copy(saveSuccess = true) }
            return
        }
        viewModelScope.launch {
            if (!persistUnsavedPhotos()) return@launch
            if (_uiState.value.errorMessage == null) {
                _uiState.update { it.copy(saveSuccess = true) }
            }
        }
    }

    /**
     * Ensures all session photos are saved/linked to the load, then invokes [onReady]
     * with the file list for sharing. Does not set [CameraUiState.saveSuccess] so the
     * caller can finish navigation after launching the share sheet.
     */
    fun persistThenShare(onReady: (List<File>) -> Unit) {
        val photos = _uiState.value.sessionPhotos
        if (photos.isEmpty() || _uiState.value.isProcessing) return
        viewModelScope.launch {
            if (!persistUnsavedPhotos()) return@launch
            if (_uiState.value.errorMessage != null) return@launch
            onReady(_uiState.value.sessionPhotos.map { it.file })
        }
    }

    /** Returns false when another capture/save already holds [CameraUiState.isProcessing]. */
    private suspend fun persistUnsavedPhotos(): Boolean {
        val ctx = attachContext.await()
        val previous = _uiState.getAndUpdate { state ->
            if (state.isProcessing || state.sessionPhotos.all { it.savedToDb }) {
                state
            } else {
                state.copy(isProcessing = true, errorMessage = null)
            }
        }
        if (previous.isProcessing) return false
        val photos = previous.sessionPhotos
        if (photos.all { it.savedToDb }) return true
        try {
            photos.forEach { photo ->
                if (photo.savedToDb) return@forEach
                val entity = photoRepository.savePhoto(
                    fileName = photo.file.name,
                    filePath = photo.file.absolutePath,
                    latitude = photo.locationData.latitude ?: 0.0,
                    longitude = photo.locationData.longitude ?: 0.0,
                    city = photo.locationData.city,
                    state = photo.locationData.state,
                    zipCode = photo.locationData.zipCode,
                    timestamp = photo.timestamp,
                    loadId = ctx.loadId,
                )
                // Mark each row the moment it is inserted: a failure on photo 3 of 5 must not
                // leave photos 1-2 unmarked and insert them a second time on retry.
                markSaved(photo.file, entity.id)
            }
            _uiState.update { it.copy(isProcessing = false) }
        } catch (e: CancellationException) {
            _uiState.update { it.copy(isProcessing = false) }
            throw e
        } catch (e: SQLiteException) {
            logFailure(TAG, "Failed to persist session photos", e)
            _uiState.update {
                it.copy(isProcessing = false, errorMessage = "save_failed")
            }
        } catch (e: IOException) {
            logFailure(TAG, "Failed to persist session photos", e)
            _uiState.update {
                it.copy(isProcessing = false, errorMessage = "save_failed")
            }
        } catch (e: IllegalArgumentException) {
            logFailure(TAG, "Failed to persist session photos", e)
            _uiState.update {
                it.copy(isProcessing = false, errorMessage = "save_failed")
            }
        } catch (e: IllegalStateException) {
            logFailure(TAG, "Failed to persist session photos", e)
            _uiState.update {
                it.copy(isProcessing = false, errorMessage = "save_failed")
            }
        }
        return true
    }

    fun clearSaveSuccess() {
        _uiState.update { it.copy(saveSuccess = false) }
    }

    private fun decodeBitmap(file: File): Bitmap? {
        val original = decodeSampledBitmap(file.absolutePath, MAX_CAPTURE_EDGE_PX) ?: return null
        return try {
            val exif = ExifInterface(file.absolutePath)
            val rotation = when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
            if (rotation == 0f) return original
            val matrix = Matrix().apply { postRotate(rotation) }
            Bitmap.createBitmap(original, 0, 0, original.width, original.height, matrix, true).also {
                if (it !== original) original.recycle()
            }
        } catch (e: SQLiteException) {
            logFailure(TAG, "EXIF orientation failed; using original", e)
            original
        } catch (e: IOException) {
            logFailure(TAG, "EXIF orientation failed; using original", e)
            original
        } catch (e: IllegalArgumentException) {
            logFailure(TAG, "EXIF orientation failed; using original", e)
            original
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalStateException) {
            logFailure(TAG, "EXIF orientation failed; using original", e)
            original
        }
    }

    companion object {
        private const val TAG = "CameraViewModel"
        private const val MAX_CAPTURE_EDGE_PX = 2048
        private const val GPS_TIMEOUT_MS = 2_500L

        /** Largest power of two that still keeps the long edge at or above [targetEdge]. */
        internal fun sampleSizeFor(longEdge: Int, targetEdge: Int): Int {
            var sample = 1
            while (longEdge / (sample * 2) >= targetEdge) sample *= 2
            return sample
        }
    }
}
