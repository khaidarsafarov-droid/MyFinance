package com.truckerload.utils

import android.content.Context
import com.truckerload.domain.ocr.TessDataInstaller
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Installs the bundled Tesseract models (tessdata_fast eng + rus, in `assets/tessdata`) on first
 * OCR use. Works offline: nothing is downloaded. Each file is copied to a temp file, checked
 * against its SHA-256 and only then moved into place, so a cut-off copy never poisons OCR.
 */
object TessDataManager {

    private const val ASSET_DIR = "tessdata"

    fun tessDataDir(context: Context): File = File(context.filesDir, "tessdata").apply { mkdirs() }

    suspend fun ensureTessData(context: Context): Boolean = withContext(Dispatchers.IO) {
        val dir = tessDataDir(context)
        TessDataInstaller.MODELS.all { model ->
            TessDataInstaller.install(model, dir) { context.assets.open("$ASSET_DIR/${model.fileName}") }
        }
    }
}
