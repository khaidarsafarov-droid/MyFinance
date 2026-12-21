package com.truckerload.share

import android.content.Context
import androidx.core.content.edit
import com.truckerload.domain.share.ShareImportCatalog
import com.truckerload.domain.share.ShareImportDestination
import com.truckerload.domain.share.ShareImportType
import com.truckerload.domain.share.SharedFileFormat
import org.json.JSONArray
import org.json.JSONObject

internal data class SharePickerRow(val type: ShareImportType, val enabled: Boolean)

internal data class ShareBannerMeta(val type: ShareImportType, val files: List<ShareKeptFile>)

internal object SharePickerRows {
    fun rows(files: List<ShareKeptFile>): List<SharePickerRow> = ShareImportCatalog.pickerOrder.map { type ->
        SharePickerRow(type = type, enabled = files.any { ShareImportCatalog.accepts(type, it.format) })
    }

    fun selection(rows: List<SharePickerRow>, preselect: ShareImportType?): ShareImportType? =
        preselect?.takeIf { wanted -> rows.any { it.type == wanted && it.enabled } }

    fun showXlsHint(files: List<ShareKeptFile>): Boolean = files.isNotEmpty() && allXls(files)

    private fun allXls(files: List<ShareKeptFile>): Boolean = files.all { it.format == SharedFileFormat.XLS }
}

internal object ShareHandoffPlan {
    fun plan(type: ShareImportType, files: List<ShareKeptFile>): Pair<ShareImportDestination, List<ShareKeptFile>>? {
        val matching = files.filter { ShareImportCatalog.accepts(type, it.format) }
        val first = matching.firstOrNull()
        val destination = first?.let { ShareImportCatalog.destination(type, it.format) }
        if (first == null || destination == null) return null
        val same = matching.filter { ShareImportCatalog.destination(type, it.format) == destination }
        return destination to same
    }
}

internal object ShareKeptFileCodec {
    fun encode(files: List<ShareKeptFile>): String {
        val array = JSONArray()
        files.forEach { file ->
            array.put(
                JSONObject()
                    .put("path", file.path)
                    .put("name", file.displayName)
                    .put("mime", file.mime)
                    .put("format", file.format.name)
                    .put("text", file.text.take(TEXT_CAP)),
            )
        }
        return array.toString()
    }

    fun decode(raw: String?): List<ShareKeptFile> {
        val array = jsonArray(raw) ?: return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                fileAt(array, index)?.let { add(it) }
            }
        }
    }

    private fun jsonArray(raw: String?): JSONArray? {
        if (raw.isNullOrBlank()) return null
        return runCatching { JSONArray(raw) }.getOrNull()
    }

    private fun fileAt(array: JSONArray, index: Int): ShareKeptFile? {
        val item = array.optJSONObject(index)
        val format = item?.optString("format")?.let { name ->
            runCatching { SharedFileFormat.valueOf(name) }.getOrNull()
        }
        val path = item?.optString("path").orEmpty()
        if (item == null || format == null || path.isBlank()) return null
        return ShareKeptFile(
            path = path,
            displayName = item.optString("name").ifBlank { "shared" },
            mime = item.optString("mime"),
            format = format,
            text = item.optString("text"),
        )
    }

    private const val TEXT_CAP = 16_000
}

/**
 * One share is imported once. The key survives rotation and process death.
 * The handoff JSON is read by the destination screen and then cleared.
 */
internal class ShareOnceStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isDone(key: String): Boolean = doneKeys().contains(key)

    fun markDone(key: String) {
        if (key.isBlank()) return
        val next = (doneKeys() + key).takeLast(MAX_DONE)
        prefs.edit {
            putString(KEY_DONE, next.joinToString("\n"))
            remove(KEY_PICKER)
            remove(KEY_PICKER_KEY)
            remove(KEY_PICKER_SELECTED)
        }
    }

    fun clearPicker() {
        prefs.edit {
            remove(KEY_PICKER)
            remove(KEY_PICKER_KEY)
            remove(KEY_PICKER_SELECTED)
        }
    }

    fun savePicker(key: String, files: List<ShareKeptFile>, selected: ShareImportType?) {
        prefs.edit {
            putString(KEY_PICKER_KEY, key)
            putString(KEY_PICKER, ShareKeptFileCodec.encode(files))
            putString(KEY_PICKER_SELECTED, selected?.name)
        }
    }

    fun picker(key: String): Pair<List<ShareKeptFile>, ShareImportType?>? {
        if (prefs.getString(KEY_PICKER_KEY, null) != key) return null
        val files = ShareKeptFileCodec.decode(prefs.getString(KEY_PICKER, null))
        val selected = prefs.getString(KEY_PICKER_SELECTED, null)
            ?.let { runCatching { ShareImportType.valueOf(it) }.getOrNull() }
        return files.takeIf { it.isNotEmpty() }?.let { it to selected }
    }

    fun saveHandoff(destination: ShareImportDestination, files: List<ShareKeptFile>, type: ShareImportType? = null) {
        val json = JSONObject()
            .put("destination", destination.name)
            .put("files", ShareKeptFileCodec.encode(files))
        prefs.edit {
            putString(KEY_HANDOFF, json.toString())
            if (type != null) {
                putString(KEY_BANNER_TYPE, type.name)
                putString(KEY_BANNER_FILES, ShareKeptFileCodec.encode(files))
            }
        }
    }

    fun takeHandoff(destination: ShareImportDestination): List<ShareKeptFile>? {
        val json = handoffJson(destination) ?: return null
        prefs.edit { remove(KEY_HANDOFF) }
        return ShareKeptFileCodec.decode(json.optString("files")).takeIf { it.isNotEmpty() }
    }

    fun peekBanner(): ShareBannerMeta? {
        val type = prefs.getString(KEY_BANNER_TYPE, null)
            ?.let { runCatching { ShareImportType.valueOf(it) }.getOrNull() }
            ?: return null
        val files = ShareKeptFileCodec.decode(prefs.getString(KEY_BANNER_FILES, null))
        return files.takeIf { it.isNotEmpty() }?.let { ShareBannerMeta(type, it) }
    }

    fun clearBanner() {
        prefs.edit {
            remove(KEY_BANNER_TYPE)
            remove(KEY_BANNER_FILES)
        }
    }

    private fun handoffJson(destination: ShareImportDestination): JSONObject? {
        val raw = prefs.getString(KEY_HANDOFF, null) ?: return null
        val json = runCatching { JSONObject(raw) }.getOrNull()
        return json?.takeIf { it.optString("destination") == destination.name }
    }

    private fun doneKeys(): List<String> = storedDone().filter { it.isNotBlank() }

    private fun storedDone(): List<String> = prefs.getString(KEY_DONE, null).orEmpty().split('\n')

    private companion object {
        const val PREFS = "truckerload_share_delivery"
        const val KEY_DONE = "done"
        const val KEY_PICKER = "picker"
        const val KEY_PICKER_KEY = "picker_key"
        const val KEY_PICKER_SELECTED = "picker_selected"
        const val KEY_HANDOFF = "handoff"
        const val KEY_BANNER_TYPE = "banner_type"
        const val KEY_BANNER_FILES = "banner_files"
        const val MAX_DONE = 40
    }
}
