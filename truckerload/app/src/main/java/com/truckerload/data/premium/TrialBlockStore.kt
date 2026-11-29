package com.truckerload.data.premium

import android.content.Context
import com.google.android.gms.auth.blockstore.Blockstore
import com.google.android.gms.auth.blockstore.RetrieveBytesRequest
import com.google.android.gms.auth.blockstore.StoreBytesData
import com.truckerload.data.local.DatabasePassphraseStore
import kotlinx.coroutines.tasks.await
import java.nio.ByteBuffer

/**
 * Keeps the in-app trial start in Google Play services Block Store, which survives an
 * uninstall and reinstall on the same phone (and a device-to-device restore). Only the
 * start time is stored, never journal data. Without Play services every call is a no-op.
 */
class TrialBlockStore(context: Context) {
    // Unit tests have no Play services; never build the client there.
    private val client = if (DatabasePassphraseStore.isRobolectric()) {
        null
    } else {
        runCatching { Blockstore.getClient(context.applicationContext) }.getOrNull()
    }

    suspend fun read(): Long? = runCatching {
        val request = RetrieveBytesRequest.Builder().setKeys(listOf(KEY)).build()
        val bytes = client?.retrieveBytes(request)?.await()?.blockstoreDataMap?.get(KEY)?.bytes
        bytes?.takeIf { it.size == Long.SIZE_BYTES }?.let { ByteBuffer.wrap(it).long }?.takeIf { it > 0L }
    }.getOrNull()

    suspend fun write(startMs: Long) {
        if (startMs <= 0L) return
        runCatching {
            val data = StoreBytesData.Builder()
                .setKey(KEY)
                .setBytes(ByteBuffer.allocate(Long.SIZE_BYTES).putLong(startMs).array())
                .setShouldBackupToCloud(true)
                .build()
            client?.storeBytes(data)?.await()
        }
    }

    private companion object {
        const val KEY = "truckorig_trial_started_at"
    }
}
