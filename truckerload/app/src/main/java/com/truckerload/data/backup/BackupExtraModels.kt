package com.truckerload.data.backup

import androidx.annotation.Keep
import com.truckerload.data.local.entities.MiscExpenseEntity
import com.truckerload.data.local.entities.PerDiemDayOverrideEntity
import com.truckerload.data.local.entities.PhotoEntity
import com.truckerload.data.local.entities.ScanEntity
import com.truckerload.domain.finance.ExpenseCategory
import com.truckerload.domain.finance.FinanceDates
import com.truckerload.domain.finance.ReimbStatus
import com.truckerload.domain.model.DocTag
import java.time.ZoneId

/**
 * Rows that older backup files did not carry: misc expenses, per-diem day overrides, and the
 * photo/scan records (GPS, date and time, city, linked load). The image and PDF bytes stay on
 * the phone. A field that is absent from the JSON means "this file does not carry it", and
 * restore leaves that table alone instead of wiping it.
 */
/**
 * Backup `miscExpenses[]` row (shared spec with iOS). Old keys stay; new keys are optional on read:
 * missing `category` = other, `reimbStatus` = none, `loadId` = null, `receiptFileName` = basename of
 * `receiptPhotoPath`, `createdAt` = `updatedAt`. `date` is always written as `yyyy-MM-dd`.
 */
@Keep
data class BackupMiscExpense(
    val id: Int = 0,
    val amountCents: Long = 0,
    val description: String = "",
    val date: String? = "",
    /** Same bare name as [receiptFileName], for older readers. */
    val receiptPhotoPath: String? = null,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val category: String? = null,
    val reimbStatus: String? = null,
    val loadId: String? = null,
    val receiptFileName: String? = null,
) {
    /** Applies the spec read rules; [zone] is the device zone for epoch / createdAt fallbacks. */
    fun normalized(zone: ZoneId = ZoneId.systemDefault()): BackupMiscExpense {
        val created = if (createdAt > 0L) createdAt else updatedAt
        val name = FinanceDates.receiptName(receiptFileName, receiptPhotoPath)
        return copy(
            date = FinanceDates.parseBackupDate(date, null, created.takeIf { it > 0L }, zone).orEmpty(),
            createdAt = created,
            category = ExpenseCategory.fromKey(category).key,
            reimbStatus = ReimbStatus.fromKey(reimbStatus).key,
            loadId = loadId?.trim()?.takeIf { it.isNotEmpty() },
            receiptFileName = name,
            receiptPhotoPath = name,
        )
    }

    fun toEntity(): MiscExpenseEntity {
        val row = normalized()
        return MiscExpenseEntity(
            id = row.id,
            amount = row.amountCents,
            description = row.description,
            date = row.date.orEmpty(),
            receiptPhotoPath = row.receiptFileName,
            createdAt = row.createdAt,
            updatedAt = row.updatedAt,
            category = row.category ?: ExpenseCategory.OTHER.key,
            reimbStatus = row.reimbStatus ?: ReimbStatus.NONE.key,
            loadId = row.loadId,
            receiptFileName = row.receiptFileName,
        )
    }

    companion object {
        fun from(row: MiscExpenseEntity): BackupMiscExpense {
            val name = FinanceDates.receiptName(row.receiptFileName, row.receiptPhotoPath)
            return BackupMiscExpense(
                id = row.id,
                amountCents = row.amount,
                description = row.description,
                date = row.date,
                receiptPhotoPath = name,
                createdAt = row.createdAt,
                updatedAt = row.updatedAt,
                category = ExpenseCategory.fromKey(row.category).key,
                reimbStatus = ReimbStatus.fromKey(row.reimbStatus).key,
                loadId = row.loadId,
                receiptFileName = name,
            )
        }
    }
}

@Keep
data class BackupPerDiemOverride(val date: String = "", val included: Boolean = false) {
    fun toEntity() = PerDiemDayOverrideEntity(date = date, included = included)

    companion object {
        fun from(row: PerDiemDayOverrideEntity) = BackupPerDiemOverride(row.date, row.included)
    }
}

@Keep
data class BackupPhoto(
    val id: String = "",
    val fileName: String = "",
    val filePath: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val city: String = "",
    val state: String = "",
    val zipCode: String = "",
    val timestamp: Long = 0,
    val loadId: String? = null,
    /** Null in backups made before document tags (2#7). */
    val docTag: String? = null,
) {
    fun toEntity(loadIdOverride: String? = loadId) = PhotoEntity(
        id = id,
        fileName = fileName,
        filePath = filePath,
        latitude = latitude,
        longitude = longitude,
        city = city,
        state = state,
        zipCode = zipCode,
        timestamp = timestamp,
        loadId = loadIdOverride,
        docTag = DocTag.normalize(docTag),
    )

    companion object {
        fun from(row: PhotoEntity) = BackupPhoto(
            id = row.id,
            fileName = row.fileName,
            filePath = row.filePath,
            latitude = row.latitude,
            longitude = row.longitude,
            city = row.city,
            state = row.state,
            zipCode = row.zipCode,
            timestamp = row.timestamp,
            loadId = row.loadId,
            docTag = row.docTag,
        )
    }
}

@Keep
data class BackupScan(
    val id: String = "",
    val fileName: String = "",
    val filePath: String = "",
    val timestamp: Long = 0,
    val fileSizeBytes: Long = 0,
    val pageCount: Int = 1,
    val ocrText: String = "",
    val loadId: String? = null,
    val category: String = "OTHER",
    /** Null in backups that predate scan links. */
    val linkedEntityType: String? = null,
    val linkedEntityId: String? = null,
    /** Null in backups made before document tags (2#7). */
    val docTag: String? = null,
) {
    fun toEntity(loadIdOverride: String? = loadId) = ScanEntity(
        id = id,
        fileName = fileName,
        filePath = filePath,
        timestamp = timestamp,
        fileSizeBytes = fileSizeBytes,
        pageCount = pageCount,
        ocrText = ocrText,
        loadId = loadIdOverride,
        category = category,
        linkedEntityType = linkedEntityType,
        linkedEntityId = linkedEntityId,
        docTag = DocTag.normalize(docTag),
    )

    companion object {
        fun from(row: ScanEntity) = BackupScan(
            id = row.id,
            fileName = row.fileName,
            filePath = row.filePath,
            timestamp = row.timestamp,
            fileSizeBytes = row.fileSizeBytes,
            pageCount = row.pageCount,
            ocrText = row.ocrText,
            loadId = row.loadId,
            category = row.category,
            linkedEntityType = row.linkedEntityType,
            linkedEntityId = row.linkedEntityId,
            docTag = row.docTag,
        )
    }
}
