package com.truckerload.presentation.screens.maintenance

import com.truckerload.domain.maintenance.MaintenancePhotoPaths
import com.truckerload.domain.maintenance.MaintenanceVisit
import com.truckerload.domain.model.MaintenanceArchiveEntry
import com.truckerload.domain.model.MaintenanceReminderType
import com.truckerload.domain.money.Money
import com.truckerload.domain.money.sum
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import com.truckerload.domain.parser.DecimalInput

private const val CENTS_PER_DOLLAR = 100.0

data class TaskDraft(
    val title: String = "",
    val startDate: String = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE),
    val reminderType: MaintenanceReminderType = MaintenanceReminderType.MILES,
    val intervalMiles: String = "",
    val odometerAtStart: String = "",
    val dueDate: String = LocalDate.now().plusMonths(1).format(DateTimeFormatter.ISO_LOCAL_DATE),
    val repeatEveryDays: String = "",
)

data class ArchiveLineDraft(
    val description: String = "",
    val amount: String = "",
) {
    fun parsedAmount(): Double? = DecimalInput.parse(amount)
}

data class ArchiveDraft(
    val serviceName: String = "",
    val serviceDate: String = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE),
    val lines: List<ArchiveLineDraft> = listOf(ArchiveLineDraft()),
    /** The single photo older builds saved on the rows. Kept as is when a visit is edited. */
    val photoPath: String? = null,
    /** Pictures added while the new-visit form is open; saved together with the visit. */
    val photoPaths: List<String> = emptyList(),
    /** Ids of the saved rows when an existing visit is being edited; empty for a new visit. */
    val editingIds: List<Long> = emptyList(),
    /** Keeps an edited visit's identity (visits are grouped by date + photo + createdAt). */
    val createdAt: Long? = null,
) {
    val isEditing: Boolean get() = editingIds.isNotEmpty()

    fun filledLines(): List<ArchiveLineDraft> =
        lines.filter { it.description.isNotBlank() || it.amount.isNotBlank() }

    /** Visit total in exact cents: invalid or negative prices count as zero until fixed. */
    fun totalMoney(): Money = filledLines()
        .map { line -> Money.fromDollars(line.parsedAmount()?.takeIf { it >= 0 } ?: 0.0) }
        .sum()

    fun lineTotal(): Double = totalMoney().cents / CENTS_PER_DOLLAR

    fun validationError(): String? {
        val filled = filledLines()
        if (filled.isEmpty()) return "empty_lines"
        filled.forEach { line ->
            if (line.description.isBlank()) return "empty_description"
            val amount = line.parsedAmount()
            if (amount == null || amount < 0) return "invalid_amount"
        }
        return null
    }

    fun toEntries(now: Long = System.currentTimeMillis()): List<MaintenanceArchiveEntry> {
        if (validationError() != null) return emptyList()
        return filledLines().map { line ->
            MaintenanceArchiveEntry(
                serviceName = serviceName.trim(),
                serviceDate = serviceDate,
                description = line.description.trim(),
                amount = Money.fromDollars(line.parsedAmount() ?: 0.0),
                photoPath = photoPath,
                createdAt = createdAt ?: now,
            )
        }
    }

    companion object {
        /** Opens a saved visit for editing: every saved row becomes one editable item. */
        fun fromVisit(visit: MaintenanceVisit): ArchiveDraft = ArchiveDraft(
            serviceName = visit.shopName,
            serviceDate = visit.serviceDate,
            lines = visit.lines.map { line ->
                ArchiveLineDraft(
                    description = line.description,
                    amount = formatAmount(line.amount.cents / CENTS_PER_DOLLAR),
                )
            }.ifEmpty { listOf(ArchiveLineDraft()) },
            photoPath = visit.lines
                .firstNotNullOfOrNull { MaintenancePhotoPaths.join(MaintenancePhotoPaths.split(it.photoPath)) },
            editingIds = visit.ids,
            createdAt = visit.createdAt,
        )

        fun formatAmount(value: Double): String = if (value > 0) String.format(Locale.US, "%.2f", value) else ""
    }
}
