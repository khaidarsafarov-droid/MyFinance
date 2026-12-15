package com.truckerload.sync.telegram

import com.truckerload.data.repository.DieselRepository
import com.truckerload.data.repository.PaycheckRepository
import com.truckerload.domain.finance.FinanceDates
import com.truckerload.domain.ingest.SavedAmount
import com.truckerload.domain.ingest.ScanDuplicateGuard
import com.truckerload.domain.model.Diesel
import com.truckerload.domain.model.Paycheck
import com.truckerload.domain.money.Money
import com.truckerload.domain.money.UnitPrice
import com.truckerload.domain.parser.PaycheckTextParser
import com.truckerload.domain.paycheck.PaycheckDates
import com.truckerload.domain.week.WeekStartDay
import com.truckerload.domain.week.WeekStartRuntime
import com.truckerload.utils.dateStringToStartOfDayMillis
import com.truckerload.utils.formatDateFromUnixSeconds
import com.truckerload.utils.getWeekNumberAndYearFromDate
import com.truckerload.utils.getWeekRange

/**
 * Shared paycheck/diesel Room writes for device Telegram bot and server inbox.
 * UI strings stay in callers; this layer returns structured outcomes only.
 */
class TelegramJournalIngest(
    private val paycheckRepository: PaycheckRepository,
    private val dieselRepository: DieselRepository,
) {
    sealed class PaycheckOutcome {
        data class Inserted(val weekNumber: Int, val year: Int, val netAmount: Double) : PaycheckOutcome()
        data class AlreadyExists(val weekNumber: Int, val year: Int) : PaycheckOutcome()
        data object InvalidAmount : PaycheckOutcome()
    }

    sealed class DieselOutcome {
        data class Inserted(val weekNumber: Int, val year: Int, val totalAmount: Double) : DieselOutcome()
        data object Duplicate : DieselOutcome()
        data object InvalidAmount : DieselOutcome()
    }

    suspend fun insertPaycheck(
        netAmount: Double,
        grossAmount: Double?,
        driverName: String?,
        weekStartDateHint: String?,
        messageDateSeconds: Long?,
        rawText: String,
        sourceFileName: String? = null,
        sourceFilePath: String? = null,
        addedAt: Long = System.currentTimeMillis(),
        allowDuplicate: Boolean = false,
    ): PaycheckOutcome {
        if (netAmount <= 0) return PaycheckOutcome.InvalidAmount
        val (weekNumber, year) = resolveWeek(weekStartDateHint, messageDateSeconds, WeekStartRuntime.loads)
        if (!allowDuplicate && paycheckRepository.getPaycheckForWeek(weekNumber, year) != null) {
            return PaycheckOutcome.AlreadyExists(weekNumber, year)
        }
        val (weekStart, weekEnd, weekLabel) = getWeekRange(weekNumber, year, WeekStartRuntime.loads)
        val statement = PaycheckTextParser.parse(rawText, sourceFileName)
        paycheckRepository.insertPaycheck(
            Paycheck(
                id = 0,
                weekNumber = weekNumber,
                year = year,
                weekLabel = weekLabel,
                weekStartDate = weekStart,
                weekEndDate = weekEnd,
                driverName = driverName,
                grossAmount = grossAmount?.let(Money::fromDollars),
                netAmount = Money.fromDollars(netAmount),
                rawExtractedText = rawText,
                sourceFileName = sourceFileName,
                addedAt = addedAt,
                sourceFilePath = sourceFilePath,
                company = statement?.company,
                depositDate = addedAt,
                deductions = statement?.deductionsAmount?.let(Money::fromDollars),
                miles = statement?.miles,
                settlementDate = PaycheckDates.settlementMillis(statement?.settlementDate),
            ),
        )
        return PaycheckOutcome.Inserted(weekNumber, year, netAmount)
    }

    suspend fun insertDiesel(
        totalAmount: Double,
        gallons: Double?,
        pricePerGallon: Double?,
        location: String?,
        dateHint: String?,
        messageDateSeconds: Long?,
        rawText: String,
        sourceFileName: String? = null,
        fingerprintSalt: String? = null,
        addedAt: Long = System.currentTimeMillis(),
    ): DieselOutcome {
        if (totalAmount <= 0) return DieselOutcome.InvalidAmount
        val existing = dieselRepository.getAllDieselOnce()
        // fillDate is the receipt (or message) day, not "now", or a last-week fill
        // lands in the current week.
        val recordedAt = dieselRecordedAtMillis(dateHint, messageDateSeconds, addedAt)
        if (isDuplicateFill(existing, rawText, fingerprintSalt, recordedAt, totalAmount)) {
            return DieselOutcome.Duplicate
        }

        val (weekNumber, year) = resolveWeek(dateHint, messageDateSeconds, WeekStartRuntime.diesel)
        val (weekStart, weekEnd, weekLabel) = getWeekRange(weekNumber, year, WeekStartRuntime.diesel)
        dieselRepository.insertDiesel(
            Diesel(
                id = 0,
                weekNumber = weekNumber,
                year = year,
                weekLabel = weekLabel,
                weekStartDate = weekStart,
                weekEndDate = weekEnd,
                totalAmount = Money.fromDollars(totalAmount),
                gallons = gallons,
                pricePerGallon = pricePerGallon?.let(UnitPrice::fromDollars),
                location = location,
                rawExtractedText = rawText,
                sourceFileName = sourceFileName,
                addedAt = recordedAt,
                fillDate = FinanceDates.localDateOf(recordedAt),
            ),
        )
        return DieselOutcome.Inserted(weekNumber, year, totalAmount)
    }

    /**
     * The same receipt text, or (camera scan first, then the PDF sent to the bot) the same total on
     * the same or the next day. Same rule as the scanner's warning and iOS `ScanDuplicateGuard`.
     */
    private fun isDuplicateFill(
        existing: List<Diesel>,
        rawText: String,
        fingerprintSalt: String?,
        recordedAt: Long,
        totalAmount: Double,
    ): Boolean {
        val fingerprint = TelegramTextFingerprint.dieselFingerprint(rawText, fingerprintSalt)
        val sameText = existing.any {
            TelegramTextFingerprint.dieselFingerprint(it.rawExtractedText, fingerprintSalt) == fingerprint
        }
        val saved = existing.map { SavedAmount(it.id.toString(), it.businessDate, it.totalAmount.cents) }
        val day = FinanceDates.localDateOf(recordedAt)
        return sameText || ScanDuplicateGuard.find(day, Money.fromDollars(totalAmount).cents, saved) != null
    }

    private fun resolveWeek(
        dateHint: String?,
        messageDateSeconds: Long?,
        firstDay: WeekStartDay,
    ): Pair<Int, Int> {
        val dateForWeek = when {
            !dateHint.isNullOrBlank() -> dateHint.trim().take(10)
            messageDateSeconds != null -> formatDateFromUnixSeconds(messageDateSeconds)
            else -> null
        }
        return getWeekNumberAndYearFromDate(dateForWeek, firstDay)
    }
}

/**
 * Instant stored on a Telegram diesel row. Receipt date wins, then the message
 * time, then [fallbackMillis] (ingest clock).
 */
internal fun dieselRecordedAtMillis(
    dateHint: String?,
    messageDateSeconds: Long?,
    fallbackMillis: Long,
): Long {
    val fromHint = dateHint?.trim()?.takeIf { it.length >= 10 }
        ?.let { dateStringToStartOfDayMillis(it.take(10)) }
    if (fromHint != null) return fromHint
    if (messageDateSeconds != null && messageDateSeconds > 0L) return messageDateSeconds * 1000L
    return fallbackMillis
}
