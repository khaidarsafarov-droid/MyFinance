package com.truckerload.presentation.screens.add

import com.truckerload.domain.model.DieselPurchaseMath
import com.truckerload.domain.money.Money
import com.truckerload.domain.money.UnitPrice
import com.truckerload.presentation.ScreenPhase
import com.truckerload.utils.AmountInputValidator

data class AddDieselUiState(
    val editingId: Int? = null,
    val gallonsText: String = "",
    val pricePerGallonText: String = "",
    val discountPriceText: String = "",
    val locationText: String = "",
    val rawExtractedText: String = "",
    /** Printed receipt total; when set it is the stored total, not gallons x price. */
    val printedTotalText: String = "",
    /** Scanned photo waiting to be copied into app storage on save. */
    val receiptUri: String? = null,
    /** Bare receipt or import file name already on the row. */
    val sourceFileName: String? = null,
    /** Receipt image or PDF already filed for the row (`Diesel.receiptFileName`), kept on edit. iOS parity. */
    val receiptFileName: String? = null,
    val recordedAtMillis: Long = System.currentTimeMillis(),
    /** Insert stamp of the row being edited; never changed by an edit. */
    val originalAddedAt: Long? = null,
    val weekNumber: Int = 1,
    val year: Int = 1970,
    val isSaving: Boolean = false,
    val isScanning: Boolean = false,
    val isResolvingLocation: Boolean = false,
    val scanMessage: String? = null,
    val error: String? = null,
    val saved: Boolean = false,
    val deleted: Boolean = false,
    val showSaveDialog: Boolean = false,
    val showFieldErrors: Boolean = false,
    val fieldErrorNonce: Int = 0,
    val draftBaseline: String? = null,
    val isLoadingRecord: Boolean = false,
    val loadFailed: Boolean = false,
) {
    fun draftSignature(): String = FormDraft.diesel(
        gallons = gallonsText,
        price = pricePerGallonText,
        discount = discountPriceText,
        location = locationText,
        recordedAtMillis = recordedAtMillis,
        weekNumber = weekNumber,
        year = year,
    )

    val isDirty: Boolean get() = FormDraft.isDirty(draftBaseline, draftSignature())

    val recordPhase: ScreenPhase
        get() = when {
            loadFailed -> ScreenPhase.Error
            isLoadingRecord -> ScreenPhase.Loading
            else -> ScreenPhase.Content
        }

    val gallons: Double? get() = AmountInputValidator.parsePositiveAmount(gallonsText)
    val pricePerGallon: UnitPrice?
        get() = AmountInputValidator.parsePositiveAmount(pricePerGallonText)?.let(UnitPrice::fromDollars)
    val discountPricePerGallon: UnitPrice?
        get() = AmountInputValidator.parsePositiveAmount(discountPriceText)?.let(UnitPrice::fromDollars)

    val calculatedTotal: Money?
        get() = DieselPurchaseMath.paidTotal(gallons, pricePerGallon, discountPricePerGallon)

    val paidTotal: Money?
        get() = DieselReceiptScan.printedTotal(printedTotalText) ?: calculatedTotal

    /** Printed minus calculated cents (pump rounding), null when there is no printed total. */
    val printedDeltaCents: Long?
        get() = DieselReceiptScan.deltaCents(DieselReceiptScan.printedTotal(printedTotalText), calculatedTotal)

    val savings: Money?
        get() = DieselPurchaseMath.savings(gallons, pricePerGallon, discountPricePerGallon)
}
