package com.truckerload.data.backup

/**
 * Counts shown before a restore replaces the journal.
 * [unbound]: no account id, or another install's id, so restore asks the "another device" question first (5#17, 5#10).
 * [accountId] is the file's own id; [localNewer] is set when this phone has edits after the backup (5#7).
 */
data class BackupRestorePreview(
    val loads: Int,
    val paychecks: Int,
    val diesel: Int,
    val exportedAtMillis: Long,
    val archive: Boolean,
    val unbound: Boolean = false,
    val accountId: String? = null,
    val localNewer: Boolean = false,
) {
    companion object {
        fun from(data: BackupData, archive: Boolean): BackupRestorePreview = BackupRestorePreview(
            loads = data.loads.size,
            paychecks = data.paychecks.size,
            diesel = data.diesel.size,
            exportedAtMillis = data.exportedAt,
            archive = archive,
            unbound = data.accountId.isNullOrBlank(),
            accountId = data.accountId,
        )
    }
}
