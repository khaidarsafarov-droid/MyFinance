package com.truckerload.data.backup

import com.truckerload.domain.finance.FinanceDates
import com.truckerload.domain.maintenance.MaintenancePhotoPaths
import com.truckerload.domain.model.Diesel
import com.truckerload.utils.StoredFileNames
import com.truckerload.utils.VerifiedFileCopy
import java.io.File
import java.io.IOException

/**
 * Moves media staged from a [BackupArchive] into the photos/scans folders and points the
 * backup's photo/scan records at them, before the journal is written.
 *
 * - A record whose row already exists here with its file is left alone (no duplicate file).
 * - A file already in the folder with the same name and bytes is reused.
 * - A different file with that name is never overwritten; the restored copy gets `name_1`.
 */
object BackupMediaPlacer {

    /** Destination folders and the ids whose row and file are already on this device. */
    class Targets(
        val photosDir: File,
        val scansDir: File,
        val presentPhotoIds: Set<String> = emptySet(),
        val presentScanIds: Set<String> = emptySet(),
    )

    class Placement(val backup: BackupData, val created: List<File>)

    fun place(contents: BackupArchive.Contents, backup: BackupData, targets: Targets): Placement {
        val created = mutableListOf<File>()
        try {
            val photos = backup.photos?.map { row ->
                val staged = contents.photos[row.id]
                if (staged == null || row.id in targets.presentPhotoIds) return@map row
                val file = settle(staged, targets.photosDir, row.fileName.ifBlank { "${row.id}.jpg" })
                if (file.second) created += file.first
                row.copy(fileName = file.first.name, filePath = file.first.absolutePath)
            }
            val scans = backup.scans?.map { row ->
                val staged = contents.scans[row.id]
                if (staged == null || row.id in targets.presentScanIds) return@map row
                val file = settle(staged, targets.scansDir, row.fileName.ifBlank { "${row.id}.pdf" })
                if (file.second) created += file.first
                row.copy(fileName = file.first.name, filePath = file.first.absolutePath)
            }
            val shared = SharedMaintenance(visitPaths = backup.maintenancePhotos.orEmpty().map { it.path }.toSet())
            val maintenance = backup.maintenanceArchive.map { row ->
                placeMaintenanceRow(row, contents, targets, created, shared)
            }
            val visitPhotos = placeVisitPhotos(backup, contents, targets, created, shared)
            val expenses = backup.miscExpenses?.map { row ->
                val staged = contents.expensePhotos["e${row.id}"] ?: return@map row
                val original = FinanceDates.receiptName(row.receiptFileName, row.receiptPhotoPath)
                val name = original ?: "e${row.id}.jpg"
                val file = settle(staged, targets.photosDir, name)
                if (file.second) created += file.first
                // Rows store a bare name; the receipt resolver also looks in the photos folder.
                row.copy(receiptPhotoPath = file.first.name, receiptFileName = file.first.name)
            }
            return Placement(
                backup.copy(
                    photos = photos,
                    scans = scans,
                    maintenanceArchive = maintenance,
                    maintenancePhotos = visitPhotos,
                    miscExpenses = expenses,
                    diesel = backup.diesel.map { row ->
                        val staged = contents.expensePhotos[BackupArchive.dieselEntryId(row.id)]
                        placeDieselReceipt(row, staged, targets, created)
                    },
                ),
                created,
            )
        } catch (e: IOException) {
            discard(created)
            throw e
        }
    }

    /** Moves a fill's receipt into place; the row keeps a bare name (the receipt resolver also looks there). */
    private fun placeDieselReceipt(row: Diesel, staged: File?, targets: Targets, created: MutableList<File>): Diesel {
        if (staged == null) return row
        val original = FinanceDates.receiptName(row.receiptFileName)
        val file = settle(staged, targets.photosDir, original ?: "d${row.id}.jpg")
        if (file.second) created += file.first
        val placed = file.first.name
        // An old row also names the photo in sourceFileName; keep the two in step.
        val source = if (row.sourceFileName == row.receiptFileName) placed else row.sourceFileName
        return row.copy(receiptFileName = placed, sourceFileName = source)
    }

    /** Moves every photo of one maintenance row (photoPath may list several, one per line) into place. */
    private fun placeMaintenanceRow(
        row: BackupMaintenanceArchive,
        contents: BackupArchive.Contents,
        targets: Targets,
        created: MutableList<File>,
        shared: SharedMaintenance,
    ): BackupMaintenanceArchive {
        val paths = MaintenancePhotoPaths.split(row.photoPath)
        if (paths.isEmpty()) return row
        val placed = paths.mapIndexed { index, path ->
            val entryId = BackupArchive.maintenanceEntryId(row.id, index)
            val staged = contents.maintenancePhotos[entryId] ?: return@mapIndexed shared.placedByPath[path] ?: path
            val name = File(path).name.ifBlank { "$entryId.jpg" }
            val file = settle(staged, targets.photosDir, name)
            if (file.second) created += file.first
            file.first.absolutePath.also { shared.placedByPath[path] = it }
        }
        // Photos that also have a visit-photo row live there only, so the restored visit does not show them twice.
        val kept = placed.filterIndexed { index, _ -> paths[index] !in shared.visitPaths }
        return row.copy(photoPath = MaintenancePhotoPaths.join(kept))
    }

    /** Visit-photo rows: their own zip entry, else the file already placed for a maintenance row. */
    private fun placeVisitPhotos(
        backup: BackupData,
        contents: BackupArchive.Contents,
        targets: Targets,
        created: MutableList<File>,
        shared: SharedMaintenance,
    ): List<BackupMaintenancePhoto>? {
        return backup.maintenancePhotos?.map { row ->
            val staged = contents.maintenanceVisitPhotos["mp${row.id}"]
                ?: return@map shared.placedByPath[row.path]?.let { row.copy(path = it) } ?: row
            val name = File(row.path).name.ifBlank { "mp${row.id}.jpg" }
            val file = settle(staged, targets.photosDir, name)
            if (file.second) created += file.first
            row.copy(path = file.first.absolutePath)
        }
    }

    /** Placement shared by all maintenance rows of one restore (GB-137 area 5 #6). */
    private class SharedMaintenance(val visitPaths: Set<String>) {
        val placedByPath = HashMap<String, String>()
    }

    /** Removes files this restore created (used when the journal write fails). */
    fun discard(files: List<File>) {
        files.forEach { runCatching { it.delete() } }
    }

    /** Returns the file the record should use, and whether this call created it. */
    private fun settle(staged: File, dir: File, fileName: String): Pair<File, Boolean> {
        dir.mkdirs()
        val name = StoredFileNames.sanitize(fileName)
        val existing = File(dir, name)
        if (VerifiedFileCopy.sameContent(staged, existing)) return existing to false
        val target = VerifiedFileCopy.freeName(dir, name)
        VerifiedFileCopy.move(staged, target)
        return target to true
    }
}
