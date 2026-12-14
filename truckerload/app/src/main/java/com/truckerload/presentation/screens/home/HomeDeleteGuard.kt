package com.truckerload.presentation.screens.home

import android.content.Context
import com.truckerload.data.local.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A load that needs a confirm dialog before deletion: it has documents or an open dispute. */
data class DeleteGuardRequest(val loadId: String, val tripId: String?, val documentCount: Int, val activeDispute: Boolean)

internal object HomeDeleteGuard {
    /** Null when the load can be deleted straight away with Undo. */
    suspend fun check(context: Context, loadId: String, tripId: String?): DeleteGuardRequest? =
        withContext(Dispatchers.IO) {
            runCatching {
                val db = AppDatabase.getInstanceForActiveUser(context.applicationContext) ?: return@runCatching null
                val documents = db.photoDao().getPhotosByLoadIdOnce(loadId).size +
                    db.scanDao().getScansByLoadIdOnce(loadId).size
                val load = db.loadDao().getLoadById(loadId)
                val dispute = load?.isDispute == true && !load.disputeCompleted
                if (documents > 0 || dispute) {
                    DeleteGuardRequest(loadId, tripId, documents, dispute)
                } else {
                    null
                }
            }.getOrNull()
        }
}
