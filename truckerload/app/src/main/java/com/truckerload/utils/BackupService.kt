@file:Suppress("ktlint")

package com.truckerload.utils
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.database.sqlite.SQLiteException
import java.io.IOException


import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.edit
import com.truckerload.R
import com.truckerload.data.backup.BackupArchive
import com.truckerload.data.backup.BackupData
import com.truckerload.data.backup.BackupDataCodec
import com.truckerload.data.backup.BackupPrefsApplier
import com.truckerload.data.backup.BackupRestoreException
import com.truckerload.data.backup.BackupRestoreParser
import com.truckerload.data.backup.BackupRestorePreview
import com.truckerload.data.backup.BackupRoomApplier
import com.truckerload.data.backup.BackupSchema
import com.truckerload.data.backup.BackupSnapshotBuilder
import com.truckerload.data.local.AppDatabase
import com.truckerload.data.local.DeletedLoadLedger
import com.truckerload.data.preferences.AccountIds
import com.truckerload.data.preferences.AuthStore
import com.truckerload.sync.MaintenanceReminderCoordinator
import com.truckerload.widget.WidgetDataUpdater
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

object BackupService {

    private const val PREFS = "backup_companion"
    private const val DEFAULT_KEEP_COUNT = 5
    private const val COMPANION_KEEP_COUNT = 5
    private const val TAG = "BackupRestore"
    private const val AUTO_BACKUP_DEBOUNCE_MS = 45_000L
    /** Cap a user-picked restore so a huge file cannot exhaust the only device copy. */
    private const val MAX_RESTORE_BYTES = 32 * 1024 * 1024

    // Auto-backup runs after edits, often with the app in the background. A failure is
    // logged; it must not crash the process.
    private val autoBackupScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, error ->
            logFailure(TAG, "Auto-backup stopped by an unexpected error", error)
        },
    )
    private val autoBackupTimestampRef = AtomicReference(SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US))
    private val autoBackupMutex = Mutex()
    @Volatile private var pendingAutoBackupJob: Job? = null

    data class CreateResult(
        val save: StorageHelper.SaveResult,
        val loadCount: Int,
        val mimeType: String = BackupSchema.JSON_MIME,
        val usedAppStorage: Boolean = false,
        val emptyJournal: Boolean = false,
    )

    /** Debounced auto-backup (coalesces rapid load edits into one write). */
    fun scheduleCreateAutoBackup(context: Context) {
        val appContext = context.applicationContext
        pendingAutoBackupJob?.cancel()
        pendingAutoBackupJob = autoBackupScope.launch {
            delay(AUTO_BACKUP_DEBOUNCE_MS)
            if (!AutoBackupPreference.isEnabled(appContext)) return@launch
            autoBackupMutex.withLock {
                runCatching { createAutoBackup(appContext) }
                    .onFailure { e -> logFailure(TAG, "createAutoBackup failed", e) }
            }
        }
    }

    suspend fun createAutoBackup(context: Context) = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val db = AppDatabase.getInstanceForActiveUser(appContext) ?: return@withContext
        val backup = BackupSnapshotBuilder.build(appContext, db)
        if (!BackupSnapshotBuilder.hasExportableContent(backup)) return@withContext

        val accountId = backup.accountId
        val json = BackupDataCodec.toJson(backup)
        val dir = autoBackupDir(appContext, accountId).apply { mkdirs() }
        val fileName = "auto_backup_${formatAutoBackupTimestamp()}.tlb"
        File(dir, fileName).writeTextAtomically(json)
        pruneAutoBackups(appContext, DEFAULT_KEEP_COUNT)
        Log.d(TAG, "createAutoBackup saved $fileName (${backup.loads.size} loads)")
    }

    suspend fun restoreFromFile(context: Context, file: File): Result<Int> = withContext(Dispatchers.IO) {
        if (!file.exists() || !file.isFile) {
            return@withContext Result.failure(
                IllegalStateException(context.getString(R.string.auto_restore_no_file))
            )
        }
        restoreFromJson(context, file.readText(Charsets.UTF_8), allowUnboundAccount = true).map { backup ->
            WidgetDataUpdater.updateWidgetData(context.applicationContext)
            backup.loads.size
        }
    }

    fun getLatestAutoBackup(context: Context): File? =
        getAutoBackups(context).firstOrNull()

    suspend fun restoreLatestAutoBackup(context: Context): Result<Int> = withContext(Dispatchers.IO) {
        // Newest file that still decodes: a torn or damaged latest file must not hide
        // the older good ones.
        val latest = latestRestorable(getAutoBackups(context))
            ?: return@withContext Result.failure(
                IllegalStateException(context.getString(R.string.auto_restore_no_file))
            )
        restoreFromFile(context, latest)
    }

    /** Newest auto-backup that still decodes, or null. Blocking I/O: call off the main thread. */
    fun getLatestRestorableAutoBackup(context: Context): File? = latestRestorable(getAutoBackups(context))

    /** First readable file of [newestFirst]; damaged newer files are skipped, not offered. */
    internal fun latestRestorable(newestFirst: List<File>): File? = newestFirst.firstOrNull { isDecodableBackup(it) }

    /** True when [file] holds a backup the codec accepts (not empty, not truncated, not too new). */
    internal fun isDecodableBackup(file: File): Boolean =
        runCatching { BackupDataCodec.decode(file.readText(Charsets.UTF_8)) }.isSuccess

    fun getAutoBackups(context: Context): List<File> =
        listOfNotNull(autoBackupDir(context), legacyAutoBackupDir(context))
            .flatMap { dir -> tlbFiles(dir) }
            .sortedByDescending { backupSortKey(it) }

    fun pruneAutoBackups(context: Context, keepCount: Int = DEFAULT_KEEP_COUNT) {
        val files = tlbFiles(autoBackupDir(context)).sortedByDescending { backupSortKey(it) }
        files.drop(keepCount).forEach { runCatching { it.delete() } }
    }

    private fun tlbFiles(dir: File): List<File> =
        dir.listFiles()?.filter { it.isFile && it.name.endsWith(".tlb", ignoreCase = true) }.orEmpty()

    suspend fun hasAutoBackups(context: Context): Boolean = withContext(Dispatchers.IO) {
        getAutoBackups(context).isNotEmpty()
    }

    /**
     * Full-account JSON (journal + maintenance + settings) for a local backup file.
     * The Room file itself is SQLCipher-encrypted. This export reads decrypted rows through
     * Room and writes JSON. Restore inserts that JSON back through Room, so a backup file never
     * holds the raw database or the passphrase.
     */
    suspend fun createBackupJson(context: Context): String? = withContext(Dispatchers.IO) {
        runCatching {
            val appContext = context.applicationContext
            val db = AppDatabase.getInstanceForActiveUser(appContext) ?: return@withContext null
            val backup = BackupSnapshotBuilder.build(appContext, db)
            if (!BackupSnapshotBuilder.hasExportableContent(backup)) return@withContext null
            BackupDataCodec.toJson(backup)
        }.getOrElse { e ->
            logFailure(TAG, "createBackupJson failed", e)
            null
        }
    }

    suspend fun restoreBackupJson(
        context: Context,
        json: String,
        allowUnboundAccount: Boolean = false,
    ): Result<BackupData> =
        restoreFromJson(context, json, allowUnboundAccount).onSuccess {
            WidgetDataUpdater.updateWidgetData(context.applicationContext)
        }

    suspend fun createManualBackup(context: Context): CreateResult? = autoBackupMutex.withLock {
        withContext(Dispatchers.IO) {
            try {
                writeManualBackup(context.applicationContext)
            } catch (e: SQLiteException) {
                logFailure(TAG, "createManualBackup failed", e)
                null
            } catch (e: IOException) {
                logFailure(TAG, "createManualBackup failed", e)
                null
            } catch (e: IllegalArgumentException) {
                logFailure(TAG, "createManualBackup failed", e)
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalStateException) {
                logFailure(TAG, "createManualBackup failed", e)
                null
            }
        }
    }

    /** Writes the zip or JSON file. Photos and scans go in one zip with backup.json. */
    private suspend fun writeManualBackup(appContext: Context): CreateResult? {
        val db = AppDatabase.getInstanceForActiveUser(appContext) ?: return null
        val backup = BackupSnapshotBuilder.build(appContext, db)
        val emptyJournal = !BackupSnapshotBuilder.hasExportableContent(backup)
        val json = BackupDataCodec.toJson(backup)
        val jsonBytes = json.toByteArray(Charsets.UTF_8)
        val media = BackupArchive.mediaEntries(backup) { MiscExpenseReceiptStore.resolve(appContext, it) }
        val withMedia = media.isNotEmpty()
        val fileName = if (withMedia) {
            BackupArchive.fileName(backup.exportedAt)
        } else {
            BackupSchema.jsonFileName(backup.exportedAt)
        }
        val mimeType = if (withMedia) BackupArchive.MIME else BackupSchema.JSON_MIME
        val writeBackup: (java.io.OutputStream) -> Unit = { out ->
            if (withMedia) BackupArchive.write(out, jsonBytes, media) else out.write(jsonBytes)
        }
        val storageHelper = StorageHelper(appContext)
        val publicSave = storageHelper.saveToPublicDownloads(
            fileName,
            BrandConstants.DOWNLOADS_FOLDER,
            mimeType,
            writeBackup,
        )
        val usedAppStorage = publicSave == null
        val saveResult = publicSave ?: run {
            val file = storageHelper.saveToAppStorage(fileName, "backups", writeBackup)
            StorageHelper.SaveResult(
                storageHelper.getShareableUri(file),
                file.absolutePath,
            )
        }
        saveCompanionBackup(appContext, fileName, json)
        LastBackup.recordManual(appContext)
        return CreateResult(
            save = saveResult,
            loadCount = backup.loads.size,
            mimeType = mimeType,
            usedAppStorage = usedAppStorage,
            emptyJournal = emptyJournal,
        )
    }

    fun shareBackupFile(context: Context, uri: Uri, mimeType: String = BackupSchema.JSON_MIME) {
        val appContext = context.applicationContext
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, appContext.getString(R.string.settings_backup_share_title))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            clipData = ClipData.newRawUri(appContext.getString(R.string.settings_backup_share_title), uri)
        }
        val chooser = Intent.createChooser(intent, appContext.getString(R.string.settings_backup_share_title)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = intent.clipData
        }
        try {
            appContext.startActivity(chooser)
        } catch (_: ActivityNotFoundException) {
            Log.w(TAG, "no app can receive the backup file")
        }
    }

    fun shareNoteText(context: Context, visibleText: String) {
        if (visibleText.isBlank()) return
        val appContext = context.applicationContext
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, visibleText)
            putExtra(Intent.EXTRA_TITLE, appContext.getString(R.string.settings_backup_share_title))
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appContext.startActivity(
            Intent.createChooser(intent, appContext.getString(R.string.settings_backup_share_title))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /** Reads the file counts without writing the journal. */
    fun peekFile(file: File): Result<BackupRestorePreview> = runCatching {
        val head = ByteArray(BackupArchive.ZIP_MAGIC.size)
        file.inputStream().use { input -> input.read(head) }
        val archive = BackupArchive.isZip(head)
        val json = if (archive) {
            file.inputStream().use { input -> BackupArchive.readJson(input, MAX_RESTORE_BYTES) }
        } else {
            val bytes = file.inputStream().use { input -> input.readCapped(MAX_RESTORE_BYTES) }
            BackupRestoreParser.parseToJson(bytes).getOrThrow()
        }
        BackupRestorePreview.from(BackupDataCodec.decode(json), archive)
    }

    @Suppress("TooGenericExceptionCaught")
    suspend fun restoreFromUri(
        context: Context,
        uri: Uri,
        allowUnboundAccount: Boolean = false,
    ): Result<String> = autoBackupMutex.withLock {
        pendingAutoBackupJob?.cancel()
        withContext(Dispatchers.IO) {
        try {
            val appContext = context.applicationContext
            if (BackupArchiveRestore.isArchive(appContext, uri)) {
                return@withContext BackupArchiveRestore.restore(appContext, uri, allowUnboundAccount, MAX_RESTORE_BYTES)
                    .map { backup -> restoreSuccessMessage(appContext, backup) }
                    .onSuccess { WidgetDataUpdater.updateWidgetData(appContext) }
            }
            val bytes = appContext.contentResolver.openInputStream(uri)?.use { input ->
                input.readCapped(MAX_RESTORE_BYTES)
            } ?: return@withContext Result.failure(BackupRestoreException.ReadFailed())

            val json = BackupRestoreParser.parseToJson(bytes)
                .getOrElse { err ->
                    Log.e(TAG, "restoreFromUri rejected: ${err.javaClass.simpleName}")
                    return@withContext Result.failure(err)
                }

            restoreFromJson(appContext, json, allowUnboundAccount)
                .onSuccess { WidgetDataUpdater.updateWidgetData(appContext) }
                .map { backup -> restoreSuccessMessage(appContext, backup) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: BackupRestoreException) {
            Result.failure(e)
        } catch (e: SQLiteException) {
            Log.e(TAG, "restoreFromUri failed: ${e.javaClass.simpleName}")
            Result.failure(e)
        
        } catch (e: IOException) {
            Log.e(TAG, "restoreFromUri failed: ${e.javaClass.simpleName}")
            Result.failure(e)
        
        } catch (e: IllegalArgumentException) {
            Log.e(TAG, "restoreFromUri failed: ${e.javaClass.simpleName}")
            Result.failure(e)
        
        } catch (e: IllegalStateException) {
            Log.e(TAG, "restoreFromUri failed: ${e.javaClass.simpleName}")
            Result.failure(e)
        } catch (e: NullPointerException) {
            Log.e(TAG, "restoreFromUri failed: ${e.javaClass.simpleName}")
            Result.failure(BackupRestoreException.Corrupted())
        }
        }
    }

    suspend fun restoreLatestCompanionBackupIfEmpty(context: Context): Result<String>? = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val db = AppDatabase.getInstanceForActiveUser(appContext) ?: return@withContext null
        if (db.loadDao().countLoads() > 0) return@withContext null
        // User deleted the last load — do not resurrect it from an older companion file.
        if (com.truckerload.data.local.DeletedLoadLedger.hasAny(appContext)) return@withContext null

        val userId = AuthStore(appContext).currentUserIdOrNull() ?: return@withContext null
        // FIX: only scan this account's companion dir — shared pool restored wrong user's journal
        val latest = listOfNotNull(companionBackupDir(appContext, userId), legacyCompanionBackupDir(appContext, userId))
            .flatMap { dir -> tlbFiles(dir) }
            .sortedByDescending { it.lastModified() }
            .firstOrNull { isDecodableBackup(it) }
            ?: return@withContext null

        Log.i(TAG, "Auto-restore from companion ${latest.name}")
        restoreFromJson(appContext, latest.readText(Charsets.UTF_8), allowUnboundAccount = true).map { backup ->
            WidgetDataUpdater.updateWidgetData(appContext)
            appContext.getString(
                R.string.backup_restore_success,
                backup.loads.size,
                backup.paychecks.size,
                backup.diesel.size
            )
        }
    }

    private fun restoreSuccessMessage(context: Context, backup: BackupData): String =
        context.getString(
            R.string.backup_restore_success,
            backup.loads.size,
            backup.paychecks.size,
            backup.diesel.size,
        )

    private fun autoBackupDir(context: Context, userId: String? = AuthStore(context).currentUserIdOrNull()): File {
        val part = AccountIds.sanitizeFilePart(userId ?: AccountIds.LOCAL_DEV)
        return File(MediaStorage.backupsRoot(context), "$part/auto")
    }

    /** Same folder in older builds' external storage; read until the migration has moved it. */
    private fun legacyAutoBackupDir(context: Context): File? {
        val part = AccountIds.sanitizeFilePart(AuthStore(context).currentUserIdOrNull() ?: AccountIds.LOCAL_DEV)
        return MediaStorage.legacyBackupsRoot(context)?.let { File(it, "$part/auto") }
    }

    private fun companionBackupDir(context: Context, userId: String): File =
        File(MediaStorage.backupsRoot(context), AccountIds.sanitizeFilePart(userId))

    private fun legacyCompanionBackupDir(context: Context, userId: String): File? =
        MediaStorage.legacyBackupsRoot(context)?.let { File(it, AccountIds.sanitizeFilePart(userId)) }

    private fun backupSortKey(file: File): String {
        val name = file.name
        val stamp = name.removePrefix("auto_backup_").removeSuffix(".tlb")
        return stamp.ifBlank { file.lastModified().toString() }
    }

    private fun saveCompanionBackup(context: Context, txtFileName: String, json: String) {
        val userId = AuthStore(context).currentUserIdOrNull() ?: AccountIds.LOCAL_DEV
        val dir = companionBackupDir(context, userId).apply { mkdirs() }
        val companion = File(dir, BackupNoteFormatter.companionFileName(txtFileName))
        companion.writeTextAtomically(json)
        // FIX: companion map was global — account B could restore A's path by display name
        companionPrefs(context, userId).edit {
            putString(txtFileName, companion.absolutePath)
        }
        pruneCompanionBackups(context, userId, dir)
    }

    /** Manual backups each leave a companion copy; keep only the newest few (5#16). */
    private fun pruneCompanionBackups(context: Context, userId: String, dir: File) {
        val stale = tlbFiles(dir).sortedByDescending { it.lastModified() }.drop(COMPANION_KEEP_COUNT)
        if (stale.isEmpty()) return
        val gone = stale.filter { runCatching { it.delete() }.getOrDefault(false) }.map { it.absolutePath }.toSet()
        val prefs = companionPrefs(context, userId)
        val keys = prefs.all.filterValues { it is String && it in gone }.keys
        if (keys.isNotEmpty()) prefs.edit { keys.forEach(::remove) }
    }

    private fun companionPrefs(context: Context, userId: String) =
        context.getSharedPreferences(
            "${PREFS}_${AccountIds.sanitizeFilePart(userId)}",
            Context.MODE_PRIVATE,
        )

    private fun java.io.InputStream.readCapped(maxBytes: Int): ByteArray {
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        var total = 0
        while (true) {
            val read = read(chunk)
            if (read < 0) break
            total += read
            if (total > maxBytes) throw BackupRestoreException.TooLarge()
            buffer.write(chunk, 0, read)
        }
        return buffer.toByteArray()
    }

    private suspend fun restoreFromJson(
        context: Context,
        json: String,
        allowUnboundAccount: Boolean = false,
    ): Result<BackupData> {
        val backup = try {
            BackupDataCodec.decode(json)
        } catch (e: BackupRestoreException) {
            return Result.failure(e)
        }
        return restoreDecoded(context, backup, allowUnboundAccount)
    }

    /** Writes an already decoded [backup] into the active journal (account check, snapshot, rollback). */
    internal suspend fun restoreDecoded(
        context: Context,
        backup: BackupData,
        allowUnboundAccount: Boolean,
    ): Result<BackupData> {
        val app = context.applicationContext
        val db = AppDatabase.getInstanceForActiveUser(app)
            ?: return Result.failure(IllegalStateException("No active user session"))
        val activeUserId = AuthStore(app).currentUserIdOrNull()
        if (backup.accountId.isNullOrBlank()) {
            if (!allowUnboundAccount) return Result.failure(BackupRestoreException.UnboundAccount())
        } else if (!allowUnboundAccount && !activeUserId.isNullOrBlank() && backup.accountId != activeUserId) {
            // Another install's id (e.g. iOS local_dev): the driver confirms it like an unbound file (5#10).
            return Result.failure(BackupRestoreException.WrongAccount())
        }
        val snapshot = try {
            BackupSnapshotBuilder.build(app, db)
        } catch (e: CancellationException) {
            throw e
        } catch (e: SQLiteException) {
            Log.e(TAG, "restore snapshot failed: ${e.javaClass.simpleName}")
            return Result.failure(BackupRestoreException.ReadFailed())
        
        } catch (e: IOException) {
            Log.e(TAG, "restore snapshot failed: ${e.javaClass.simpleName}")
            return Result.failure(BackupRestoreException.ReadFailed())
        
        } catch (e: IllegalArgumentException) {
            Log.e(TAG, "restore snapshot failed: ${e.javaClass.simpleName}")
            return Result.failure(BackupRestoreException.ReadFailed())
        
        } catch (e: IllegalStateException) {
            Log.e(TAG, "restore snapshot failed: ${e.javaClass.simpleName}")
            return Result.failure(BackupRestoreException.ReadFailed())
        
        }
        return catchingNullPointer(app, db, snapshot) {
            try {
            BackupRoomApplier.applyFullReplace(db, backup)
            backup.loads.forEach { load ->
                DeletedLoadLedger.allowAgain(app, load.id, load.tripId)
            }
            BackupRoomApplier.pruneOrphanMedia(db)
            BackupPrefsApplier.apply(app, backup.appSettings)
            BackupPrefsApplier.applyRateMap(app, backup.rateMapPrefs)
            runCatching { MaintenanceReminderCoordinator.syncBlocking(app) }
            Result.success(backup)
        } catch (e: CancellationException) {
            throw e
        } catch (e: SQLiteException) {
            Log.e(TAG, "restore failed, rolling back journal: ${e.javaClass.simpleName}")
            runCatching {
                BackupRoomApplier.applyFullReplace(db, snapshot)
                BackupPrefsApplier.apply(app, snapshot.appSettings)
                MaintenanceReminderCoordinator.syncBlocking(app)
            }.onFailure { rollback ->
                if (rollback is CancellationException) throw rollback
                Log.e(TAG, "restore rollback failed: ${rollback.javaClass.simpleName}")
            }
            Result.failure(e)
        
        } catch (e: IOException) {
            Log.e(TAG, "restore failed, rolling back journal: ${e.javaClass.simpleName}")
            runCatching {
                BackupRoomApplier.applyFullReplace(db, snapshot)
                BackupPrefsApplier.apply(app, snapshot.appSettings)
                MaintenanceReminderCoordinator.syncBlocking(app)
            }.onFailure { rollback ->
                if (rollback is CancellationException) throw rollback
                Log.e(TAG, "restore rollback failed: ${rollback.javaClass.simpleName}")
            }
            Result.failure(e)
        
        } catch (e: IllegalArgumentException) {
            Log.e(TAG, "restore failed, rolling back journal: ${e.javaClass.simpleName}")
            runCatching {
                BackupRoomApplier.applyFullReplace(db, snapshot)
                BackupPrefsApplier.apply(app, snapshot.appSettings)
                MaintenanceReminderCoordinator.syncBlocking(app)
            }.onFailure { rollback ->
                if (rollback is CancellationException) throw rollback
                Log.e(TAG, "restore rollback failed: ${rollback.javaClass.simpleName}")
            }
            Result.failure(e)
        
        } catch (e: IllegalStateException) {
            Log.e(TAG, "restore failed, rolling back journal: ${e.javaClass.simpleName}")
            rollbackJournal(app, db, snapshot)
            Result.failure(e)
            }
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun catchingNullPointer(
        app: Context,
        db: AppDatabase,
        snapshot: BackupData,
        block: suspend () -> Result<BackupData>,
    ): Result<BackupData> = try {
        block()
    } catch (e: NullPointerException) {
        Log.e(TAG, "restore failed, rolling back journal: ${e.javaClass.simpleName}")
        rollbackJournal(app, db, snapshot)
        Result.failure(BackupRestoreException.Corrupted())
    }

    private suspend fun rollbackJournal(app: Context, db: AppDatabase, snapshot: BackupData) {
        runCatching {
            BackupRoomApplier.applyFullReplace(db, snapshot)
            BackupPrefsApplier.apply(app, snapshot.appSettings)
            MaintenanceReminderCoordinator.syncBlocking(app)
        }.onFailure { rollback ->
            if (rollback is CancellationException) throw rollback
            Log.e(TAG, "restore rollback failed: ${rollback.javaClass.simpleName}")
        }
    }

    private fun formatAutoBackupTimestamp(): String =
        synchronized(autoBackupTimestampRef) {
            autoBackupTimestampRef.get().format(Date())
        }
}
