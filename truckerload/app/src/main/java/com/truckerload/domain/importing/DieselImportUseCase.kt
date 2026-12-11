package com.truckerload.domain.importing

import com.truckerload.domain.finance.FinanceDates
import com.truckerload.domain.model.Diesel
import com.truckerload.domain.money.Money
import com.truckerload.domain.money.UnitPrice
import com.truckerload.domain.money.sum
import com.truckerload.domain.store.DieselStore
import com.truckerload.domain.week.WeekStartRuntime
import com.truckerload.utils.getMillisForWeek
import com.truckerload.utils.getWeekNumberAndYearFromDate
import com.truckerload.utils.getWeekRange
import java.util.Calendar
import java.util.Locale
import javax.inject.Inject

class DieselImportUseCase @Inject constructor(private val diesel: DieselStore) {

    suspend fun buildReview(import: DieselSpreadsheetImport): DieselImportReview {
        val preview = import.fills.map { fill -> toDiesel(import, fill, id = 0) }
        val existing = preview
            .map { it.weekNumber to it.year }
            .distinct()
            .flatMap { (week, year) -> diesel.getDieselForWeekOnce(week, year) }
            .distinctBy { it.id }
        val comparison = DieselImportComparison(
            existingCount = existing.size,
            importedCount = preview.size,
            existingTotal = existing.map { it.totalAmount }.sum().cents / 100.0,
            importedTotal = preview.map { it.totalAmount }.sum().cents / 100.0,
            existingGallons = existing.sumOf { it.gallons ?: 0.0 },
            importedGallons = preview.sumOf { it.gallons ?: 0.0 },
        )
        return DieselImportReview(
            import = import,
            existing = existing,
            importedPreview = preview,
            comparison = comparison,
            hasConflict = existing.isNotEmpty(),
        )
    }

    suspend fun apply(review: DieselImportReview, action: DieselImportAction) {
        when (action) {
            DieselImportAction.ADD_FROM_FILE -> diesel.insertNewFills(review.importedPreview)
            DieselImportAction.REPLACE_WEEK -> diesel.replaceImportedWeeks(review.importedPreview)
        }
    }

    fun toDiesel(import: DieselSpreadsheetImport, fill: ParsedDieselFill, id: Int): Diesel {
        val (weekNumber, year) = weekOf(import, fill)
        val (weekStart, weekEnd, weekLabel) = getWeekRange(weekNumber, year, WeekStartRuntime.diesel)
        val addedAt = fill.transactionDate?.let { dateToMillis(it) }
            ?: getMillisForWeek(weekNumber, year, WeekStartRuntime.diesel)
        return Diesel(
            id = id,
            weekNumber = weekNumber,
            year = year,
            weekLabel = weekLabel,
            weekStartDate = weekStart,
            weekEndDate = weekEnd,
            totalAmount = Money.fromDollars(fill.totalAmount),
            gallons = fill.gallons,
            pricePerGallon = fill.pricePerGallon?.let(UnitPrice::fromDollars),
            discountPricePerGallon = fill.discountPricePerGallon?.let(UnitPrice::fromDollars),
            location = fill.location,
            rawExtractedText = fill.rawLine,
            sourceFileName = import.fileName,
            addedAt = addedAt,
            fillDate = FinanceDates.localDateOf(addedAt),
        )
    }

    private fun weekOf(import: DieselSpreadsheetImport, fill: ParsedDieselFill): Pair<Int, Int> {
        val stamped = fill.weekNumber?.let { week ->
            fill.year?.takeIf { year -> year > 0 }?.let { year -> week to year }
        }?.takeIf { (week, _) -> week > 0 }
        val dated = fill.transactionDate?.takeIf { it.isNotBlank() }?.let { date ->
            getWeekNumberAndYearFromDate(date, WeekStartRuntime.diesel)
                .takeIf { (week, year) -> week > 0 && year > 0 }
        }
        return stamped ?: dated ?: (import.weekNumber to import.year)
    }

    private fun dateToMillis(isoDate: String): Long {
        val parts = isoDate.split("-")
        if (parts.size != 3) return System.currentTimeMillis()
        val cal = Calendar.getInstance(Locale.US).apply {
            clear()
            set(Calendar.YEAR, parts[0].toInt())
            set(Calendar.MONTH, parts[1].toInt() - 1)
            set(Calendar.DAY_OF_MONTH, parts[2].toInt())
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }
}
