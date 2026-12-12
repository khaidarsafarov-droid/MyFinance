package com.truckerload.presentation.screens.add

import android.content.Context
import androidx.core.net.toUri
import com.truckerload.domain.model.Diesel
import com.truckerload.domain.model.DieselPurchaseMath
import com.truckerload.domain.money.Money
import com.truckerload.utils.AmountInputValidator
import com.truckerload.utils.MiscExpenseReceiptStore
import com.truckerload.utils.applyUtcDatePickerDay
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Receipt facts that the pump math cannot rebuild: the printed total (the receipt is the source
 * of truth, never the rounded gallons x price product) and the receipt date.
 */
internal object DieselReceiptScan {

    /** The printed total the driver kept or typed, or null when the box is blank or invalid. */
    fun printedTotal(text: String): Money? = AmountInputValidator.parsePositiveAmount(text)?.let(Money::fromDollars)

    /** True when the box holds text that is not a positive amount. */
    fun printedTotalInvalid(text: String): Boolean = text.isNotBlank() && printedTotal(text) == null

    /** Printed minus calculated, in cents; null when either side is missing. 0 means they agree. */
    fun deltaCents(printed: Money?, calculated: Money?): Long? {
        if (printed == null || calculated == null) return null
        return printed.cents - calculated.cents
    }

    /** Box text for a saved row: blank when the total is just gallons x price, else the stored total. */
    fun printedTextForEdit(existing: Diesel): String {
        val calculated = DieselPurchaseMath.paidTotal(
            existing.gallons,
            existing.pricePerGallon,
            existing.discountPricePerGallon,
        )
        return if (calculated != null && calculated.cents == existing.totalAmount.cents) {
            ""
        } else {
            existing.totalAmount.formatPlain()
        }
    }

    /** The receipt date onto the picker value, keeping the local time of day. Null keeps [current]. */
    fun recordedAtFromReceipt(isoDate: String?, current: Long): Long {
        val day = isoDate
            ?.let { runCatching { LocalDate.parse(it.take(ISO_DATE_LENGTH)) }.getOrNull() }
            ?: return current
        val utcMidnight = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        return applyUtcDatePickerDay(utcMidnight, current)
    }

    /** Copies the scanned photo into app storage; returns its bare name, or null on failure. */
    fun persistReceipt(context: Context, uri: String?): String? {
        if (uri.isNullOrBlank()) return null
        return MiscExpenseReceiptStore.persistBareName(context, uri.toUri(), prefix = "rcpt")
    }

    /**
     * Files the receipt on the row: a fresh photo wins, else the receipt already on the row stays (an edit
     * no longer drops it). [Diesel.sourceFileName] keeps the photo name too, for older readers. iOS parity:
     * `DieselEditorView` saves the image as `receiptFileName`.
     */
    fun withReceipt(diesel: Diesel, freshReceipt: String?, existingReceipt: String?): Diesel = diesel.copy(
        sourceFileName = freshReceipt ?: diesel.sourceFileName,
        receiptFileName = freshReceipt ?: existingReceipt,
    )

    private const val ISO_DATE_LENGTH = 10
}
