package com.truckerload.presentation.screens.add

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import java.io.File
import java.io.IOException

/**
 * Full paste/PDF text lives in a cache file. [SavedStateHandle] keeps only a short
 * preview so process death cannot throw TransactionTooLargeException.
 */
internal class AddLoadRawDraftStore(private val directory: File, private val savedStateHandle: SavedStateHandle) {
    private val gate = Any()
    private var generation = 0

    fun restore(): String {
        val staged = savedStateHandle.get<String>(KEY_RAW).orEmpty()
        val onDisk = readFile()
        if (onDisk != null && preview(onDisk) == staged) return onDisk
        return staged
    }

    /** True when the handle preview and the cache file already match [fullText]. */
    fun isSynced(fullText: String): Boolean {
        val staged = savedStateHandle.get<String>(KEY_RAW).orEmpty()
        if (staged != preview(fullText)) return false
        val onDisk = readFile()
        return if (fullText.isEmpty()) onDisk == null else onDisk == fullText
    }

    /** Stores the preview immediately and returns the generation for [writeIfCurrent]. */
    fun stage(fullText: String): Int = synchronized(gate) {
        val next = ++generation
        savedStateHandle[KEY_RAW] = preview(fullText)
        next
    }

    fun clear() {
        synchronized(gate) {
            generation += 1
            savedStateHandle[KEY_RAW] = ""
            draftFile().delete()
        }
    }

    fun writeIfCurrent(writeGeneration: Int, fullText: String) {
        val tmp = File(directory, "$FILE_NAME.$writeGeneration.tmp")
        try {
            if (fullText.isNotEmpty()) tmp.writeText(fullText, Charsets.UTF_8)
            synchronized(gate) {
                if (writeGeneration != generation) return
                publishFile(tmp, fullText)
            }
        } catch (error: IOException) {
            Log.w(TAG, "Could not store the add-load draft", error)
        } finally {
            if (tmp.exists()) tmp.delete()
        }
    }

    private fun publishFile(tmp: File, fullText: String) {
        val dest = draftFile()
        if (fullText.isEmpty()) {
            dest.delete()
            return
        }
        if (!tmp.renameTo(dest)) dest.writeText(fullText, Charsets.UTF_8)
    }

    private fun readFile(): String? {
        val file = draftFile()
        if (!file.isFile) return null
        return runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
    }

    private fun draftFile(): File = File(directory, FILE_NAME)

    companion object {
        const val PREVIEW_MAX_BYTES = 12 * 1024
        const val KEY_RAW = "add_load_raw_text"
        private const val FILE_NAME = "add_load_raw_draft.txt"
        private const val SIGNATURE_PLAIN_MAX_CHARS = 4 * 1024
        private const val TAG = "AddLoadRawDraft"

        fun preview(fullText: String): String {
            val bytes = fullText.encodeToByteArray()
            if (bytes.size <= PREVIEW_MAX_BYTES) return fullText
            return bytes.copyOf(PREVIEW_MAX_BYTES).decodeToString().trimEnd { it == '\uFFFD' }
        }

        /** Dirty-check token. Long pastes must not be copied into the saved-state bundle. */
        fun signatureToken(fullText: String): String = if (fullText.length <= SIGNATURE_PLAIN_MAX_CHARS) {
            fullText
        } else {
            fullText.length.toString() + ":" + fullText.hashCode().toString()
        }
    }
}
