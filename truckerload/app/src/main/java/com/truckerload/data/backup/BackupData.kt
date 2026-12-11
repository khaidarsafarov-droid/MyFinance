package com.truckerload.data.backup

import androidx.annotation.Keep
import com.truckerload.domain.model.Diesel
import com.truckerload.domain.model.Load
import com.truckerload.domain.model.Paycheck

/**
 * JSON backup payload shared by export and import ([BackupDataCodec]).
 *
 * Photos/scans binaries are not in this JSON; a manual export packs them beside it in a
 * [BackupArchive] zip.
 * Schema v2 adds maintenance (ТО), archive receipts metadata, and app settings
 * so a file restore brings back the full account, not only the journal.
 *
 * [schemaVersion] is the backup-format version. [version] is the legacy alias
 * written by older app builds; readers accept either.
 */
@Keep
data class BackupData(
    /** 0 = unset (legacy JSON); writers always emit [BackupSchema.CURRENT]. */
    val schemaVersion: Int = 0,
    val version: Int = 0,
    val exportedAt: Long = System.currentTimeMillis(),
    /** Owning TruckerLoad account id; restore refuses cross-account injection when set. */
    val accountId: String? = null,
    val loads: List<Load> = emptyList(),
    val paychecks: List<Paycheck> = emptyList(),
    val diesel: List<Diesel> = emptyList(),
    val maintenanceTasks: List<BackupMaintenanceTask> = emptyList(),
    val maintenanceArchive: List<BackupMaintenanceArchive> = emptyList(),
    /** Photos attached to service visits. Null = file predates the field. */
    val maintenancePhotos: List<BackupMaintenancePhoto>? = null,
    /** Last "Update odometer" reading `{ value, at }`. Null = not set or the file predates it. */
    val odometerCalibration: BackupOdometerCalibration? = null,
    val appSettings: BackupAppSettings? = null,
    /** Null = this file predates the field; restore keeps the local rows. */
    val miscExpenses: List<BackupMiscExpense>? = null,
    val perDiemOverrides: List<BackupPerDiemOverride>? = null,
    /** Photo and scan records (GPS, date and time). File bytes stay on the phone. */
    val photos: List<BackupPhoto>? = null,
    val scans: List<BackupScan>? = null,
    /** Week starts (`yyyy-MM-dd`) marked "Off duty" on the Paycheck screen. Null = file predates the field. */
    val paycheckOffDutyWeeks: List<String>? = null,
    /** Driver type, filing status, quarterly mode. Null = file predates the field (driver type is then inferred). */
    val taxProfile: BackupTaxProfile? = null,
    /** Recorded 1040-ES payments. Null = file predates the field; local rows stay. */
    val taxPayments: List<BackupTaxPayment>? = null,
    /** Rate map direction, period, miles basis, selected state. Null = file predates the field. */
    val rateMapPrefs: BackupRateMapPrefs? = null,
)
