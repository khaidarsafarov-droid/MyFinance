package com.truckerload.data.backup

import com.truckerload.data.local.entities.PhotoEntity
import com.truckerload.data.local.entities.ScanEntity
import com.truckerload.domain.model.DocTag

/**
 * Restore onto a photo or scan row that already exists on the device.
 *
 * The local row wins; the backup only fills what is missing locally: a dead file path, an
 * empty document tag, a load link that was cleared (for example by orphan pruning) when that
 * load is restored, and an empty scan link. A local value is never overwritten.
 */
internal object BackupMediaMerge {

    fun photo(
        existing: PhotoEntity,
        backup: BackupPhoto,
        restoredLoadIds: Set<String>,
        repairPath: Boolean,
    ): PhotoEntity {
        var row = existing
        if (repairPath) row = row.copy(fileName = backup.fileName, filePath = backup.filePath)
        if (row.docTag == null) DocTag.normalize(backup.docTag)?.let { row = row.copy(docTag = it) }
        restoredLink(row.loadId, backup.loadId, restoredLoadIds)?.let { row = row.copy(loadId = it) }
        return row
    }

    fun scan(
        existing: ScanEntity,
        backup: BackupScan,
        restoredLoadIds: Set<String>,
        repairPath: Boolean,
    ): ScanEntity {
        var row = existing
        if (repairPath) row = row.copy(fileName = backup.fileName, filePath = backup.filePath)
        if (row.docTag == null) DocTag.normalize(backup.docTag)?.let { row = row.copy(docTag = it) }
        restoredLink(row.loadId, backup.loadId, restoredLoadIds)?.let { row = row.copy(loadId = it) }
        // A scan linked on the other phone (or before a reinstall) gets the file's link; a local link stays.
        if (row.linkedEntityType == null && backup.linkedEntityType != null) {
            row = row.copy(linkedEntityType = backup.linkedEntityType, linkedEntityId = backup.linkedEntityId)
        }
        return row
    }

    /** The backup's load id, only when the local link is empty and that load is restored. */
    private fun restoredLink(localLoadId: String?, backupLoadId: String?, restoredLoadIds: Set<String>): String? =
        backupLoadId?.takeIf { localLoadId.isNullOrBlank() && it in restoredLoadIds }
}
