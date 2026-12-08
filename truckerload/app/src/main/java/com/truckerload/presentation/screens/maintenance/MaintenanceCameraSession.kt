package com.truckerload.presentation.screens.maintenance

import android.app.Application
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.SavedStateHandle
import java.io.File

/**
 * The camera file path lives in [SavedStateHandle], so a process death while
 * the system camera is open can still find the photo when the result arrives.
 */
internal class MaintenanceCameraSession(private val app: Application, private val savedStateHandle: SavedStateHandle) {
    fun prepareCapture(): Uri {
        clearPendingFile()
        val file = createTempReceiptFile(app.cacheDir)
        savedStateHandle[KEY] = file.absolutePath
        return FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
    }

    /** The photo file when the camera reported success and the file has bytes. */
    fun takeResult(success: Boolean): File? {
        val path = savedStateHandle.get<String>(KEY)
        savedStateHandle[KEY] = null
        val file = path?.let(::File)
        if (isUsableCapture(success, file)) return file
        if (file != null) MaintenanceReceiptDelete.delete(file)
        return null
    }

    fun clearPendingFile() {
        val path = savedStateHandle.get<String>(KEY) ?: return
        savedStateHandle[KEY] = null
        MaintenanceReceiptDelete.delete(File(path))
    }

    private fun isUsableCapture(success: Boolean, file: File?): Boolean {
        if (!success || file == null || !file.exists()) return false
        return file.length() > 0L
    }

    private companion object {
        const val KEY = "maintenance_pending_camera_file"
    }
}

internal object MaintenanceReceiptDelete {
    fun delete(file: File) {
        runCatching { file.delete() }
    }
}
