package com.truckerload.data.backup

import android.annotation.SuppressLint
import com.truckerload.domain.maintenance.MaintenancePhotoPaths
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Backup with media: a zip holding `backup.json` (the same JSON as a plain backup) first,
 * then `media/photos/<photoId>` and `media/scans/<scanId>` with each file's original bytes.
 * Diesel receipts ride as `media/receipts/d<dieselId>` (rate-con files are scans already).
 * An older build skips the prefixes it does not know, so the archive stays readable there.
 * Bytes are copied unchanged, so a JPEG keeps its EXIF (GPS, date, time).
 *
 * Writing and reading stream one entry at a time; memory use does not grow with the library.
 * A plain JSON backup (older builds, auto and companion copies, old Drive copies) still restores as before.
 */
object BackupArchive {
    const val MIME = "application/zip"
    const val JSON_ENTRY = "backup.json"
    private const val PHOTO_PREFIX = "media/photos/"
    private const val SCAN_PREFIX = "media/scans/"
    private const val MAINTENANCE_PREFIX = "media/maintenance/"
    private const val MAINTENANCE_VISIT_PREFIX = "media/maintphotos/"
    private const val EXPENSE_PREFIX = "media/expenses/"
    private const val DIESEL_RECEIPT_PREFIX = "media/receipts/"
    private const val BUFFER = 64 * 1024

    /** Ids become staging file names: a letter or digit first, then letters, digits, `-`, `_`, `.`. */
    private val SAFE_ID = Regex("^[A-Za-z0-9][A-Za-z0-9_.-]{0,127}$")

    /** Free space kept on the device while extracting, so a restore cannot fill the disk. */
    const val MIN_FREE_BYTES = 64L * 1024 * 1024

    data class MediaEntry(val name: String, val file: File)

    class Contents(
        val json: String,
        val photos: Map<String, File>,
        val scans: Map<String, File>,
        val maintenancePhotos: Map<String, File> = emptyMap(),
        val maintenanceVisitPhotos: Map<String, File> = emptyMap(),
        /** Receipt files by entry id: `e<expenseId>` for expenses, `d<dieselId>` for fills. */
        val expensePhotos: Map<String, File> = emptyMap(),
    )

    fun fileName(exportedAt: Long): String = BackupSchema.jsonFileName(exportedAt).removeSuffix(".json") + ".zip"

    /** Zip local-file signature `PK\u0003\u0004`. */
    val ZIP_MAGIC = "PK\u0003\u0004".toByteArray(Charsets.ISO_8859_1)

    /** True when [head] starts with [ZIP_MAGIC]. */
    fun isZip(head: ByteArray): Boolean {
        if (head.size < ZIP_MAGIC.size) return false
        return ZIP_MAGIC.indices.all { head[it] == ZIP_MAGIC[it] }
    }

    /** Photo and scan files of [backup] that exist on this device. */
    fun mediaEntries(backup: BackupData, receiptFile: (String) -> File? = { File(it) }): List<MediaEntry> {
        val photos = backup.photos.orEmpty().mapNotNull { row ->
            entry(PHOTO_PREFIX, row.id, row.filePath)
        }
        val scans = backup.scans.orEmpty().mapNotNull { row ->
            entry(SCAN_PREFIX, row.id, row.filePath)
        }
        // photoPath may list several photos, one per line. The first keeps the old entry name
        // `m<rowId>`; the others are `m<rowId>_<index>`.
        // Every row of a visit lists the visit's photos, and visit-photo rows name them again:
        // each file goes into the zip once (GB-137 area 5 #6).
        val packed = HashSet<String>()
        val maintenance = backup.maintenanceArchive.flatMap { row ->
            MaintenancePhotoPaths.split(row.photoPath).mapIndexedNotNull { index, path ->
                if (packed.add(path)) entry(MAINTENANCE_PREFIX, maintenanceEntryId(row.id, index), path) else null
            }
        }
        val visitPhotos = backup.maintenancePhotos.orEmpty().mapNotNull { row ->
            if (packed.add(row.path)) entry(MAINTENANCE_VISIT_PREFIX, "mp${row.id}", row.path) else null
        }
        val expenses = backup.miscExpenses.orEmpty().mapNotNull { row ->
            val name = row.receiptFileName ?: row.receiptPhotoPath ?: return@mapNotNull null
            val path = receiptFile(name)?.absolutePath ?: return@mapNotNull null
            entry(EXPENSE_PREFIX, "e${row.id}", path)
        }
        return photos + scans + maintenance + visitPhotos + expenses + dieselReceipts(backup, receiptFile)
    }

    /** Receipt photo or PDF of each fill, by the bare name on the row (same store as expense receipts). */
    private fun dieselReceipts(backup: BackupData, receiptFile: (String) -> File?): List<MediaEntry> {
        return backup.diesel.mapNotNull { row ->
            val name = row.receiptFileName?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val path = receiptFile(name)?.absolutePath ?: return@mapNotNull null
            entry(DIESEL_RECEIPT_PREFIX, dieselEntryId(row.id), path)
        }
    }

    /** Zip entry id of the receipt of diesel row [rowId]. */
    fun dieselEntryId(rowId: Int): String = "d$rowId"

    /** Zip entry id of photo [index] of maintenance row [rowId]. */
    fun maintenanceEntryId(rowId: Long, index: Int): String = if (index == 0) "m$rowId" else "m${rowId}_$index"

    private fun entry(prefix: String, id: String, path: String): MediaEntry? {
        if (!SAFE_ID.matches(id) || path.isBlank()) return null
        val file = File(path)
        return if (file.isFile) MediaEntry(prefix + id, file) else null
    }

    /**
     * Writes the archive to [out] and finishes the zip without closing [out].
     * A file deleted between listing and writing is skipped, not an error.
     */
    fun write(out: OutputStream, jsonBytes: ByteArray, media: List<MediaEntry>) {
        val buffered = BufferedOutputStream(out, BUFFER)
        val zip = ZipOutputStream(buffered)
        zip.setLevel(Deflater.DEFAULT_COMPRESSION)
        zip.putNextEntry(ZipEntry(JSON_ENTRY))
        zip.write(jsonBytes)
        zip.closeEntry()
        // JPEG and PDF are already compressed.
        zip.setLevel(Deflater.NO_COMPRESSION)
        media.forEach { item ->
            val input = runCatching { FileInputStream(item.file) }.getOrNull() ?: return@forEach
            input.use { source ->
                zip.putNextEntry(ZipEntry(item.name).apply { time = item.file.lastModified() })
                source.copyTo(zip, BUFFER)
                zip.closeEntry()
            }
        }
        zip.finish()
        buffered.flush()
    }

    /**
     * Reads an archive from [input]. Media go to `staging/p/<id>` and `staging/s/<id>`; only an id
     * that passes [SAFE_ID] becomes a file name, never the entry path. Unknown entries are skipped.
     *
     * @throws BackupRestoreException.InvalidFormat when there is no `backup.json`
     * @throws BackupRestoreException.TooLarge when `backup.json` is over [maxJsonBytes]
     * @throws IOException when the device runs low on space or the stream breaks
     */
    fun read(input: InputStream, staging: File, maxJsonBytes: Int, minFreeBytes: Long = MIN_FREE_BYTES): Contents {
        staging.mkdirs()
        val reader = EntryReader(staging, maxJsonBytes, minFreeBytes)
        ZipInputStream(BufferedInputStream(input, BUFFER)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) reader.accept(zip, entry.name)
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        val text = reader.json ?: throw BackupRestoreException.InvalidFormat()
        return Contents(
            text,
            reader.photos,
            reader.scans,
            reader.maintenancePhotos,
            reader.maintenanceVisitPhotos,
            reader.expensePhotos,
        )
    }

    /**
     * Reads only `backup.json`. Media entries are skipped, so a preview does not
     * unpack photos onto disk.
     */
    fun readJson(input: InputStream, maxJsonBytes: Int): String {
        var json: String? = null
        ZipInputStream(BufferedInputStream(input, BUFFER)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && entry.name == JSON_ENTRY) {
                    json = String(readCapped(zip, maxJsonBytes), Charsets.UTF_8)
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        return json ?: throw BackupRestoreException.InvalidFormat()
    }

    private class EntryReader(val staging: File, val maxJsonBytes: Int, val minFreeBytes: Long) {
        var json: String? = null
        val photos = HashMap<String, File>()
        val scans = HashMap<String, File>()
        val maintenancePhotos = HashMap<String, File>()
        val maintenanceVisitPhotos = HashMap<String, File>()
        val expensePhotos = HashMap<String, File>()

        fun accept(zip: ZipInputStream, name: String) {
            when {
                name == JSON_ENTRY -> json = String(readCapped(zip, maxJsonBytes), Charsets.UTF_8)

                name.startsWith(PHOTO_PREFIX) ->
                    stage(zip, name.removePrefix(PHOTO_PREFIX), File(staging, "p"), minFreeBytes)
                        ?.let { photos[it.name] = it }

                name.startsWith(SCAN_PREFIX) ->
                    stage(zip, name.removePrefix(SCAN_PREFIX), File(staging, "s"), minFreeBytes)
                        ?.let { scans[it.name] = it }

                name.startsWith(MAINTENANCE_PREFIX) ->
                    stage(zip, name.removePrefix(MAINTENANCE_PREFIX), File(staging, "m"), minFreeBytes)
                        ?.let { maintenancePhotos[it.name] = it }

                name.startsWith(MAINTENANCE_VISIT_PREFIX) ->
                    stage(zip, name.removePrefix(MAINTENANCE_VISIT_PREFIX), File(staging, "mp"), minFreeBytes)
                        ?.let { maintenanceVisitPhotos[it.name] = it }

                name.startsWith(EXPENSE_PREFIX) ->
                    stage(zip, name.removePrefix(EXPENSE_PREFIX), File(staging, "e"), minFreeBytes)
                        ?.let { expensePhotos[it.name] = it }

                name.startsWith(DIESEL_RECEIPT_PREFIX) ->
                    stage(zip, name.removePrefix(DIESEL_RECEIPT_PREFIX), File(staging, "d"), minFreeBytes)
                        ?.let { expensePhotos[it.name] = it }
            }
        }
    }

    /** Streams one entry to `dir/<id>`; the staged file's name is the record id. */
    private fun stage(zip: ZipInputStream, id: String, dir: File, minFreeBytes: Long): File? {
        if (!SAFE_ID.matches(id)) return null
        dir.mkdirs()
        val target = File(dir, id)
        val buffer = ByteArray(BUFFER)
        var sinceCheck = 0L
        FileOutputStream(target).use { out ->
            var read = zip.read(buffer)
            while (read >= 0) {
                out.write(buffer, 0, read)
                sinceCheck += read
                if (sinceCheck >= SPACE_CHECK_BYTES) {
                    sinceCheck = 0
                    requireSpace(dir, minFreeBytes)
                }
                read = zip.read(buffer)
            }
        }
        requireSpace(dir, minFreeBytes)
        return target
    }

    // A floor that stops a restore before the disk fills up, not an allocation: usableSpace is the
    // conservative number we want here (cached data the system could clear is not counted on).
    @SuppressLint("UsableSpace")
    private fun requireSpace(dir: File, minFreeBytes: Long) {
        if (dir.usableSpace < minFreeBytes) throw IOException("not enough free space")
    }

    private fun readCapped(input: InputStream, maxBytes: Int): ByteArray {
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(BUFFER)
        var total = 0
        var read = input.read(chunk)
        while (read >= 0) {
            total += read
            if (total > maxBytes) throw BackupRestoreException.TooLarge()
            buffer.write(chunk, 0, read)
            read = input.read(chunk)
        }
        return buffer.toByteArray()
    }

    private const val SPACE_CHECK_BYTES = 8L * 1024 * 1024
}
