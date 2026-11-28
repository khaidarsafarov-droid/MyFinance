package com.truckerload.domain.ingest

import com.truckerload.domain.model.Load
import com.truckerload.domain.parser.DecimalInput
import com.truckerload.domain.parser.DieselTextParser
import com.truckerload.domain.parser.LoadParsingEngine
import com.truckerload.domain.parser.ParseInput
import com.truckerload.domain.parser.PaycheckTextParser
import com.truckerload.domain.parser.ServiceReceiptTextParser
import java.util.Locale

/**
 * Pulls journal fields from OCR / file text using the same parsers as in-app add flows.
 */
object ReceiptFieldExtractor {

    private val moneyToken = Regex("""\$\s*([\d,]+(?:\.\d{2})?)""")
    private val gallonsToken = Regex("""([\d]+(?:\.\d+)?)\s*(?:gal|gallons|гл)\b""", RegexOption.IGNORE_CASE)
    private val tripToken = Regex("""\b(T-[A-Z0-9]{6,})\b""", RegexOption.IGNORE_CASE)

    @Suppress("LongMethod", "CyclomaticComplexMethod")
    fun extract(
        text: String,
        fileName: String? = null,
        messageDateSeconds: Long? = null,
        preParsedLoads: List<Load>? = null,
    ): ReceiptPreview {
        val kind = ReceiptKindClassifier.classify(text, fileName)
        val paycheck = PaycheckTextParser.parse(text, fileName)
        val diesel = DieselTextParser.parse(text)
        val receipt = ServiceReceiptTextParser.parse(text)
        val load = if (preParsedLoads != null) {
            preParsedLoads.firstOrNull()
        } else {
            LoadParsingEngine.parse(
                if (fileName.isNullOrBlank()) {
                    ParseInput.PlainText(text)
                } else {
                    ParseInput.ExtractedDocument(text, fileName = fileName)
                },
            ).getOrNull()?.firstOrNull()
        }
        val resolvedKind = when {
            kind != ReceiptKind.UNKNOWN -> kind
            load != null -> ReceiptKind.LOAD
            else -> kind
        }

        val amount = when (resolvedKind) {
            ReceiptKind.PAYCHECK -> paycheck?.netAmount ?: receipt.amount ?: firstMoney(text)

            ReceiptKind.DIESEL, ReceiptKind.DEF ->
                diesel?.totalAmount ?: receipt.amount ?: firstMoney(text)

            ReceiptKind.LOAD -> load?.totalRate?.takeIf { it.isPositive() }?.cents?.div(100.0)

            ReceiptKind.UNKNOWN ->
                paycheck?.netAmount ?: diesel?.totalAmount ?: load?.totalRate?.cents?.div(100.0) ?: receipt.amount
        }

        val isLoad = resolvedKind == ReceiptKind.LOAD
        val paycheckDoc = resolvedKind == ReceiptKind.PAYCHECK
        val gallons = if (isLoad) {
            null
        } else {
            diesel?.gallons ?: gallonsToken.find(text)?.groupValues?.get(1)?.toDoubleOrNull()
        }
        val ppg = if (isLoad) null else diesel?.pricePerGallon
        val date = when {
            isLoad -> load?.date
            else -> paycheck?.weekStartDate ?: diesel?.date ?: receipt.date?.takeIf { it.isNotBlank() }
        }
        val location = if (isLoad) {
            load?.pointA?.takeIf { it.isNotBlank() }
        } else {
            diesel?.location ?: receipt.serviceName
        }
        val vendor = if (isLoad) null else diesel?.vendor ?: receipt.serviceName
        val highlight = amount?.let { formatMoneyToken(it, text) }

        return ReceiptPreview(
            kind = resolvedKind,
            amount = amount?.takeIf { it > 0 },
            gallons = gallons,
            pricePerGallon = ppg,
            date = date?.takeIf { it.isNotBlank() },
            location = location?.takeIf { it.isNotBlank() },
            vendor = vendor?.takeIf { it.isNotBlank() },
            driverName = paycheck?.driverName,
            tripId = if (paycheckDoc) {
                null
            } else {
                load?.tripId?.takeIf { it.isNotBlank() }
                    ?: tripToken.find(text)?.groupValues?.get(1)
            },
            miles = if (paycheckDoc) {
                paycheck?.miles?.takeIf { it > 0 }
            } else {
                load?.totalMiles?.takeIf { it > 0 }
            },
            pointA = if (paycheckDoc) null else load?.pointA?.takeIf { it.isNotBlank() },
            pointB = if (paycheckDoc) null else load?.pointB?.takeIf { it.isNotBlank() },
            extractedText = text.trim(),
            highlightToken = highlight,
            sourceFileName = fileName,
            messageDateSeconds = messageDateSeconds,
            grossAmount = if (paycheckDoc) paycheck?.grossAmount?.takeIf { it > 0 } else null,
        )
    }

    private fun firstMoney(text: String): Double? {
        val values = moneyToken.findAll(text).mapNotNull { match ->
            parseMoney(match.groupValues[1]).takeIf { it > 0 }
        }.toList()
        return values.lastOrNull()
    }

    private fun parseMoney(raw: String): Double = DecimalInput.parse(raw) ?: 0.0

    private fun formatMoneyToken(amount: Double, text: String): String? {
        val cents = String.format(Locale.US, "%.2f", amount)
        val whole = String.format(Locale.US, "%.0f", amount)
        val candidates = listOf(
            "$$cents",
            cents,
            "$$whole",
            whole,
            cents.replace(".", ","),
        )
        return candidates.firstOrNull { token ->
            text.contains(token, ignoreCase = true)
        }
    }
}
