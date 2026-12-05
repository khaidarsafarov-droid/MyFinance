package com.truckerload.share

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.truckerload.domain.share.ImportDestination
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.UUID

internal data class PendingSharedImport(
    val path: String,
    val mime: String?,
    val displayName: String,
    val destination: ImportDestination,
    val token: String,
    val sourceKey: String,
)

/**
 * One incoming file waiting for the screen that already imports that type.
 * Survives rotation and process death. [consume] hands it off once.
 */
internal fun pendingImportRoute(item: PendingSharedImport?, ready: Boolean): String? {
    val route = item?.destination?.route.orEmpty()
    return route.takeIf { ready && it.isNotBlank() }
}

internal object PendingSharedImportStore {

    private const val PREFS = "truckerload_shared_import"
    private const val KEY_PATH = "path"
    private const val KEY_MIME = "mime"
    private const val KEY_NAME = "name"
    private const val KEY_DEST = "dest"
    private const val KEY_TOKEN = "token"
    private const val KEY_SOURCE = "source"

    private val pending = MutableStateFlow<PendingSharedImport?>(null)
    val flow: StateFlow<PendingSharedImport?> = pending.asStateFlow()

    @Synchronized
    fun stage(context: Context, item: PendingSharedImport) {
        val current = pending.value
        if (item.sourceKey.isNotEmpty() && current?.sourceKey == item.sourceKey) return
        pending.value = item
        write(context, item)
    }

    fun newItem(file: File, mime: String?, name: String, dest: ImportDestination, key: String): PendingSharedImport {
        val token = UUID.randomUUID().toString()
        return PendingSharedImport(
            path = file.absolutePath,
            mime = mime,
            displayName = name,
            destination = dest,
            token = token,
            sourceKey = key,
        )
    }

    @Synchronized
    fun restore(context: Context) {
        if (pending.value != null) return
        pending.value = read(context)
    }

    @Synchronized
    fun consume(context: Context, destination: ImportDestination): PendingSharedImport? {
        val current = pending.value ?: read(context)
        if (current == null || current.destination != destination) return null
        pending.value = null
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { clear() }
        return current
    }

    fun peek(): PendingSharedImport? = pending.value

    private fun write(context: Context, item: PendingSharedImport) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString(KEY_PATH, item.path)
            putString(KEY_MIME, item.mime)
            putString(KEY_NAME, item.displayName)
            putString(KEY_DEST, item.destination.name)
            putString(KEY_TOKEN, item.token)
            putString(KEY_SOURCE, item.sourceKey)
        }
    }

    private fun read(context: Context): PendingSharedImport? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val item = decode(prefs)
        if (item == null && prefs.contains(KEY_PATH)) prefs.edit { clear() }
        return item
    }

    private fun decode(prefs: SharedPreferences): PendingSharedImport? {
        val path = prefs.getString(KEY_PATH, null)
        val destination = storedDestination(prefs.getString(KEY_DEST, null))
        if (path == null || destination == null || !File(path).isFile) return null
        return PendingSharedImport(
            path = path,
            mime = prefs.getString(KEY_MIME, null),
            displayName = prefs.getString(KEY_NAME, "").orEmpty(),
            destination = destination,
            token = prefs.getString(KEY_TOKEN, null) ?: UUID.randomUUID().toString(),
            sourceKey = prefs.getString(KEY_SOURCE, "").orEmpty(),
        )
    }

    private fun storedDestination(raw: String?): ImportDestination? {
        val parsed = raw?.let { runCatching { ImportDestination.valueOf(it) }.getOrNull() }
        return parsed
    }
}
