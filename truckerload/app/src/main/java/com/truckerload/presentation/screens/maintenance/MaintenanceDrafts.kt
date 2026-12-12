package com.truckerload.presentation.screens.maintenance

import com.truckerload.domain.maintenance.MaintenanceCategory
import com.truckerload.domain.maintenance.MaintenancePhotoPaths
import com.truckerload.domain.maintenance.MaintenanceVisit
import com.truckerload.domain.model.MaintenanceArchiveEntry
import com.truckerload.domain.model.MaintenanceTask
import com.truckerload.domain.money.Money
import com.truckerload.domain.money.sum
import com.truckerload.domain.parser.DecimalInput
import com.truckerload.domain.units.MeasurementUnits
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToLong

private const val CENTS_PER_DOLLAR = 100.0
private val ISO: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
internal const val ISO_DATE_LENGTH = 10

/** Typed distances are in the display unit (mi or km); storage is always miles. */
internal object DistanceInput {
    @Suppress("ReturnCount")
    fun toMiles(raw: String, metric: Boolean): Long? {
        val value = DecimalInput.parse(raw) ?: return null
        if (!value.isFinite() || value < 0) return null
        return MeasurementUnits.storedDistance(value, metric).roundToLong()
    }

    fun fromMiles(miles: Number?, metric: Boolean): String {
        val value = miles?.toDouble()?.takeIf { it > 0.0 } ?: return ""
        return MeasurementUnits.displayDistance(value, metric).roundToLong().toString()
    }

    fun digits(raw: String): String = raw.filter { it.isDigit() || it == '.' || it == ',' }
}

/**
 * Add / edit reminder. Repeat is explicit: every N miles and/or every N days, both optional.
 * With both set the reminder is due by whichever comes first.
 */
data class TaskDraft(
    val title: String = "",
    /** Date of the last service (start of the cycle). */
    val startDate: String = LocalDate.now().format(ISO),
    val intervalMiles: String = "",
    val intervalDays: String = "",
    /** Truck odometer at the last service. */
    val odometerAtStart: String = "",
    /** Target date. Empty = from start date + days, or none. */
    val dueDate: String = "",
    /** Id of the reminder being edited; 0 for a new one. */
    val editingId: Long = 0L,
) {
    val isEditing: Boolean get() = editingId > 0L

    /** Due date shown in the form: the typed one, else start + days. */
    @Suppress("ReturnCount")
    fun effectiveDueDate(): String? {
        if (dueDate.isNotBlank()) return dueDate
        val days = intervalDays.trim().toIntOrNull()?.takeIf { it > 0 } ?: return null
        val start = runCatching { LocalDate.parse(startDate.take(ISO_DATE_LENGTH), ISO) }.getOrNull() ?: return null
        return start.plusDays(days.toLong()).format(ISO)
    }

    companion object {
        fun fromTask(task: MaintenanceTask, metric: Boolean): TaskDraft = TaskDraft(
            title = task.title,
            startDate = task.startDate,
            intervalMiles = DistanceInput.fromMiles(task.intervalMiles, metric),
            intervalDays = task.intervalDays?.toString().orEmpty(),
            odometerAtStart = DistanceInput.fromMiles(task.odometerAtStart, metric),
            dueDate = task.dueDate.orEmpty(),
            editingId = task.id,
        )
    }
}

data class ArchiveLineDraft(val description: String = "", val amount: String = "") {
    fun parsedAmount(): Double? = DecimalInput.parse(amount)
}

data class ArchiveDraft(
    val serviceName: String = "",
    val serviceDate: String = LocalDate.now().format(ISO),
    val lines: List<ArchiveLineDraft> = listOf(ArchiveLineDraft()),
    /** Truck odometer at the visit in the display unit; optional. */
    val odometer: String = "",
    val category: MaintenanceCategory = MaintenanceCategory.OTHER,
    /** The single photo older builds saved on the rows. Kept as is when a visit is edited. */
    val photoPath: String? = null,
    /** Pictures added while the new-visit form is open; saved together with the visit. */
    val photoPaths: List<String> = emptyList(),
    /** Ids of the saved rows when an existing visit is being edited; empty for a new visit. */
    val editingIds: List<Long> = emptyList(),
    /** Keeps an edited visit's identity (visits are grouped by date + photo + createdAt). */
    val createdAt: Long? = null,
    /** File name of the saved scan this new visit came from; linked to the visit on save. */
    val scanFileName: String? = null,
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
        if (odometer.isNotBlank() && DecimalInput.parse(odometer) == null) return "invalid_odometer"
        return null
    }

    fun toEntries(now: Long = System.currentTimeMillis(), metric: Boolean = false): List<MaintenanceArchiveEntry> {
        if (validationError() != null) return emptyList()
        val odo = DistanceInput.toMiles(odometer, metric)?.takeIf { it > 0L }
        return filledLines().map { line ->
            MaintenanceArchiveEntry(
                serviceName = serviceName.trim(),
                serviceDate = serviceDate,
                description = line.description.trim(),
                amount = Money.fromDollars(line.parsedAmount() ?: 0.0),
                photoPath = photoPath,
                createdAt = createdAt ?: now,
                odometer = odo,
                category = category.key,
            )
        }
    }

    companion object {
        /** Opens a saved visit for editing: every saved row becomes one editable item. */
        fun fromVisit(visit: MaintenanceVisit, metric: Boolean = false): ArchiveDraft = ArchiveDraft(
            serviceName = visit.shopName,
            serviceDate = visit.serviceDate,
            lines = visit.lines.map { line ->
                ArchiveLineDraft(
                    description = line.description,
                    amount = formatAmount(line.amount.cents / CENTS_PER_DOLLAR),
                )
            }.ifEmpty { listOf(ArchiveLineDraft()) },
            odometer = DistanceInput.fromMiles(visit.odometer, metric),
            category = visit.category,
            photoPath = visit.lines
                .firstNotNullOfOrNull { MaintenancePhotoPaths.join(MaintenancePhotoPaths.split(it.photoPath)) },
            editingIds = visit.ids,
            createdAt = visit.createdAt,
        )

        fun formatAmount(value: Double): String = if (value > 0) String.format(Locale.US, "%.2f", value) else ""
    }
}

/**
 * "Done" on a reminder: one short form that saves a service visit and schedules the next cycle.
 * [cost] is used when no line items are entered; with items, the visit total is their sum.
 */
data class DoneDraft(
    val taskId: Long,
    val title: String,
    val date: String = LocalDate.now().format(ISO),
    val odometer: String = "",
    /** Estimated odometer in miles shown as "Est: X mi" (null when unknown). */
    val estimateMiles: Long? = null,
    /** Odometer of this reminder's previous service, miles. */
    val previousMiles: Long? = null,
    val cost: String = "",
    val shop: String = "",
    val lines: List<ArchiveLineDraft> = emptyList(),
    val photoPaths: List<String> = emptyList(),
    val canSchedule: Boolean = false,
    val scheduleNext: Boolean = false,
    val category: MaintenanceCategory = MaintenanceCategory.infer(title),
) {
    fun filledLines(): List<ArchiveLineDraft> = lines.filter { it.description.isNotBlank() || it.amount.isNotBlank() }

    @Suppress("ReturnCount")
    fun validationError(metric: Boolean, needsOdometer: Boolean): String? {
        if (odometer.isNotBlank() && DistanceInput.toMiles(odometer, metric) == null) return "invalid_odometer"
        if (needsOdometer && (DistanceInput.toMiles(odometer, metric) ?: 0L) <= 0L) return "invalid_odometer"
        if (cost.isNotBlank() && (DecimalInput.parse(cost)?.takeIf { it >= 0 } == null)) return "invalid_amount"
        filledLines().forEach { line ->
            if (line.description.isBlank()) return "empty_description"
            val amount = line.parsedAmount()
            if (amount == null || amount < 0) return "invalid_amount"
        }
        return null
    }

    fun totalMoney(): Money = savedRows().map { it.second }.sum()

    /** Rows to save: "reminder title — cost" first (always when there are no items), then the items. */
    private fun savedRows(): List<Pair<String, Money>> {
        val filled = filledLines()
        val items = filled.map { it.description.trim() to Money.fromDollars(it.parsedAmount() ?: 0.0) }
        val costTyped = cost.isNotBlank()
        if (filled.isNotEmpty() && !costTyped) return items
        val costRow = title.trim() to Money.fromDollars(DecimalInput.parse(cost)?.takeIf { it >= 0 } ?: 0.0)
        return listOf(costRow) + items
    }

    /** History rows for the visit (see [savedRows]). */
    fun toEntries(now: Long, metric: Boolean): List<MaintenanceArchiveEntry> {
        val odo = DistanceInput.toMiles(odometer, metric)?.takeIf { it > 0L }
        val rows = savedRows()
        return rows.map { (description, amount) ->
            MaintenanceArchiveEntry(
                serviceName = shop.trim(),
                serviceDate = date,
                description = description,
                amount = amount,
                createdAt = now,
                odometer = odo,
                category = category.key,
            )
        }
    }
}

/** "Update odometer": the real reading in the display unit. */
data class OdometerDraft(val value: String = "", val estimateMiles: Long? = null)
