package com.truckerload.data.backup

/** Counts shown before a restore replaces the journal. */
@Suppress("MaxLineLength")
data class BackupRestorePreview(val loads: Int, val paychecks: Int, val diesel: Int, val exportedAtMillis: Long, val archive: Boolean) {
    companion object {
        fun from(data: BackupData, archive: Boolean): BackupRestorePreview = BackupRestorePreview(
            loads = data.loads.size,
            paychecks = data.paychecks.size,
            diesel = data.diesel.size,
            exportedAtMillis = data.exportedAt,
            archive = archive,
        )
    }
}
