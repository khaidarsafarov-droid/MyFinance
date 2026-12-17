package com.truckerload.data.backup

import android.content.Context
import com.truckerload.data.local.AppDatabase
import com.truckerload.data.local.toDomain
import com.truckerload.data.preferences.AuthStore
import com.truckerload.data.preferences.RateMapPrefsStore
import com.truckerload.data.preferences.RpmThresholdsStore
import com.truckerload.data.preferences.SettingsDataStore
import com.truckerload.data.preferences.WeeklyProfitGoalStore
import com.truckerload.data.repository.DieselRepository
import com.truckerload.data.repository.LoadRepository
import com.truckerload.data.repository.PaycheckRepository
import com.truckerload.data.repository.TaxProfileCodec
import com.truckerload.data.repository.TaxRepository
import com.truckerload.domain.maintenance.MaintenancePhotoPaths
import com.truckerload.domain.model.MaintenanceArchiveEntry
import com.truckerload.domain.model.MaintenanceTask

/** Builds a full-account [BackupData] (journal + ТО + settings) for a backup file. */
object BackupSnapshotBuilder {

    suspend fun build(context: Context, db: AppDatabase): BackupData {
        val app = context.applicationContext
        val accountId = AuthStore(app).currentUserIdOrNull()
        val loads = LoadRepository(db).getAllLoadsOnce()
        val paychecks = PaycheckRepository(db).getAllPaychecksOnce()
        val diesel = DieselRepository(db).getAllDieselOnce()
        val maintenanceDao = db.maintenanceDao()
        val tasks = maintenanceDao.getAllTasksOnce().map { it.toDomain() }
        val storedPhotos = maintenanceDao.getAllPhotosOnce()
        val archive = maintenanceDao.getAllArchiveOnce().map { it.toDomain() }.let { rows ->
            // Same format as iOS: every row of a visit lists all of the visit's photos, one per line.
            val byVisit = storedPhotos.groupBy { it.visitCreatedAt }
            rows.map { row ->
                val paths = MaintenancePhotoPaths.split(row.photoPath) +
                    byVisit[row.createdAt].orEmpty().map { it.path }
                row.copy(photoPath = MaintenancePhotoPaths.join(paths))
            }
        }
        val settings = exportSettings(app, accountId)
        return BackupData(
            schemaVersion = BackupSchema.CURRENT,
            version = BackupSchema.CURRENT,
            accountId = accountId,
            loads = loads,
            paychecks = paychecks,
            diesel = diesel,
            maintenanceTasks = tasks.map { it.toBackup() },
            maintenanceArchive = archive.map { it.toBackup() },
            // GB-137 area 5 #6: keep the visit-photo rows (id, visit, addedAt). The files ride once in the zip.
            maintenancePhotos = storedPhotos.map(BackupMaintenancePhoto::from),
            odometerCalibration = maintenanceDao.getCalibration()?.toDomain()?.let(BackupOdometerCalibration::from),
            appSettings = settings,
            miscExpenses = db.miscExpenseDao().getAll().map(BackupMiscExpense::from),
            perDiemOverrides = db.perDiemDayOverrideDao().getAll().map(BackupPerDiemOverride::from),
            photos = db.photoDao().getAllPhotosOnce().map(BackupPhoto::from),
            scans = db.scanDao().getAllScansOnce().map(BackupScan::from),
            paycheckOffDutyWeeks = PaycheckRepository(db).getOffDutyWeeksOnce(),
            taxProfile = db.taxDao().getProfile()?.let { BackupTaxProfile.from(TaxProfileCodec.toSettings(it)) },
            taxPayments = TaxRepository(db).allPayments().map(BackupTaxPayment::from),
            rateMapPrefs = accountId?.let { BackupRateMapPrefs.from(RateMapPrefsStore(app, it).current.value) },
        )
    }

    /** Journal / ТО rows only — [appSettings] alone must not trigger an empty export. */
    fun hasExportableContent(backup: BackupData): Boolean =
        backup.loads.isNotEmpty() ||
                backup.paychecks.isNotEmpty() ||
                backup.diesel.isNotEmpty() ||
                backup.maintenanceTasks.isNotEmpty() ||
                backup.maintenanceArchive.isNotEmpty() ||
                !backup.miscExpenses.isNullOrEmpty() ||
                !backup.photos.isNullOrEmpty() ||
                !backup.scans.isNullOrEmpty()

    private suspend fun exportSettings(context: Context, accountId: String?): BackupAppSettings {
        val settings = SettingsDataStore(context)
        val userId = accountId ?: return BackupAppSettings(
            themeModeOrdinal = settings.getThemeModeOnce().ordinal,
            languageOrdinal = settings.getExplicitLanguageOnce()?.ordinal,
            reduceMotion = settings.getReduceMotionOnce(),
            oledDark = settings.getOledDarkOnce(),
            dynamicColor = settings.getDynamicColorOnce(),
            parserAutoUpdate = settings.getParserAutoUpdateOnce(),
            parserPriceThresholdPercent = settings.getParserPriceThresholdOnce(),
            quietHoursEnabled = settings.getQuietHoursEnabledOnce(),
            quietHoursStart = settings.getQuietHoursStartOnce(),
            quietHoursEnd = settings.getQuietHoursEndOnce(),
            quietHoursStartMinutes = settings.getQuietHoursStartOnce(),
            quietHoursEndMinutes = settings.getQuietHoursEndOnce(),
            notifyMissingWeek = settings.getNotifyMissingWeekOnce(),
            notifyMaintenance = settings.getNotifyMaintenanceOnce(),
            lastEquipmentType = settings.getLastEquipmentTypeOnce()?.name,
            loadWeekStartDay = settings.getLoadWeekStartDayOnce().calendarDay,
            dieselWeekStartDay = settings.getDieselWeekStartDayOnce().calendarDay,
            distanceUnit = settings.getExplicitDistanceUnitOnce()?.storageTag,
        )
        val goals = WeeklyProfitGoalStore(context, userId)
        val rpm = RpmThresholdsStore(context, userId).thresholds.value
        return BackupAppSettings(
            themeModeOrdinal = settings.getThemeModeOnce().ordinal,
            languageOrdinal = settings.getExplicitLanguageOnce()?.ordinal,
            reduceMotion = settings.getReduceMotionOnce(),
            oledDark = settings.getOledDarkOnce(),
            dynamicColor = settings.getDynamicColorOnce(),
            parserAutoUpdate = settings.getParserAutoUpdateOnce(),
            parserPriceThresholdPercent = settings.getParserPriceThresholdOnce(),
            quietHoursEnabled = settings.getQuietHoursEnabledOnce(),
            quietHoursStart = settings.getQuietHoursStartOnce(),
            quietHoursEnd = settings.getQuietHoursEndOnce(),
            quietHoursStartMinutes = settings.getQuietHoursStartOnce(),
            quietHoursEndMinutes = settings.getQuietHoursEndOnce(),
            notifyMissingWeek = settings.getNotifyMissingWeekOnce(),
            notifyMaintenance = settings.getNotifyMaintenanceOnce(),
            lastEquipmentType = settings.getLastEquipmentTypeOnce()?.name,
            weeklyProfitGoal = goals.getGoal().takeIf { goals.isConfigured },
            rpmMinProfit = rpm.minProfit,
            rpmTargetProfit = rpm.targetProfit,
            loadWeekStartDay = settings.getLoadWeekStartDayOnce().calendarDay,
            dieselWeekStartDay = settings.getDieselWeekStartDayOnce().calendarDay,
            distanceUnit = settings.getExplicitDistanceUnitOnce()?.storageTag,
        )
    }

    private fun MaintenanceTask.toBackup() = BackupMaintenanceTask(
        id = id,
        title = title,
        startDate = startDate,
        reminderType = reminderType.name,
        intervalMiles = intervalMiles,
        odometerAtStart = odometerAtStart,
        dueDate = dueDate,
        repeatIntervalDays = repeatIntervalDays,
        intervalDays = repeatIntervalDays,
        snoozeMiles = snoozeMiles.takeIf { it > 0L },
        isCompleted = isCompleted,
        completedAt = completedAt,
        notifiedAt = notifiedAt,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    private fun MaintenanceArchiveEntry.toBackup() = BackupMaintenanceArchive(
        id = id,
        serviceName = serviceName,
        serviceDate = serviceDate,
        description = description,
        amount = amount.cents / 100.0,
        photoPath = photoPath,
        ocrText = ocrText,
        createdAt = createdAt,
        odometer = odometer,
        category = category,
    )
}
