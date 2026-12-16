package com.truckerload.data.backup

/**
 * Counts shown before a restore replaces the journal.
 * [unbound]: the file has no account id, so restore needs the "another device" confirmation first (5#17).
 */
data class BackupRestorePreview(
    val loads: Int,
    val paychecks: Int,
    val diesel: Int,
    val exportedAtMillis: Long,
    val archive: Boolean,
    val unbound: Boolean = false,
) {
    companion object {
        fun from(data: BackupData, archive: Boolean): BackupRestorePreview = BackupRestorePreview(
            loads = data.loads.size,
            paychecks = data.paychecks.size,
            diesel = data.diesel.size,
            exportedAtMillis = data.exportedAt,
            archive = archive,
            unbound = data.accountId.isNullOrBlank(),
        )
    }
}
