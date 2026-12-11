package com.truckerload.domain.ocr

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest

/**
 * Copies one bundled Tesseract model into place: temp file first, SHA-256 check, then an atomic
 * rename. A verified file leaves a `.sha256` marker so later runs skip the 4 MB hash.
 */
object TessDataInstaller {
    data class Model(val lang: String, val sha256: String) {
        val fileName: String get() = "$lang.traineddata"
    }

    /** tessdata_fast models shipped in `assets/tessdata` (github.com/tesseract-ocr/tessdata_fast). */
    val MODELS = listOf(
        Model("eng", "7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2"),
        Model("rus", "e16e5e036cce1d9ec2b00063cf8b54472625b9e14d893a169e2b0dedeb4df225"),
    )

    fun install(model: Model, dir: File, source: () -> InputStream): Boolean {
        val target = File(dir, model.fileName)
        val marker = File(dir, "${model.fileName}.sha256")
        val verified = when {
            target.exists() && marker.exists() && marker.readText().trim() == model.sha256 -> true
            target.exists() && sha256(target) == model.sha256 -> true
            else -> copyVerified(model, source, target, marker)
        }
        if (verified && !marker.exists()) marker.writeText(model.sha256)
        return verified
    }

    private fun copyVerified(model: Model, source: () -> InputStream, target: File, marker: File): Boolean {
        val tmp = File(target.parentFile, "${model.fileName}.tmp")
        val ok = try {
            source().use { input -> tmp.outputStream().use { input.copyTo(it) } }
            sha256(tmp) == model.sha256 && moveInto(tmp, target, marker)
        } catch (_: IOException) {
            false
        }
        tmp.delete()
        return ok
    }

    private fun moveInto(tmp: File, target: File, marker: File): Boolean {
        marker.delete()
        if (tmp.renameTo(target)) return true
        target.delete()
        return tmp.renameTo(target)
    }

    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private const val BUFFER_SIZE = 64 * 1024
}
