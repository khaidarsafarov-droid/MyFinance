package com.truckerload.domain.ingest

import com.truckerload.domain.parser.DeliveryDateFinder
import com.truckerload.domain.parser.DieselReceiptExtractor
import com.truckerload.domain.parser.DieselTextParser
import com.truckerload.domain.parser.FieldConfidence
import com.truckerload.domain.parser.LoadBusinessDate
import com.truckerload.domain.parser.PaycheckTextParser
import com.truckerload.domain.parser.PickupDateFinder
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToLong

/**
 * One reading of a document, with a [FieldConfidence] badge per field. Values are integers as
 * text (cents, thousandths of a gallon) so both apps compare exactly.
 */
data class ReceiptReading(
    val kind: ReceiptKind,
    val fields: Map<String, String> = emptyMap(),
    val confidence: Map<String, FieldConfidence> = emptyMap(),
) {
    operator fun get(key: String): String? = fields[key]
}

/**
 * One entry point for every scan, shared with iOS `ReceiptParsingEngine`. Both apps run the same
 * `receipt_vectors.json` against it, so a receipt reads the same on Android and iPhone.
 *
 * Field keys: `date` (yyyy-MM-dd business date), `totalCents`, `gallonsMilli`, `ppgMilli`,
 * `grossCents`, `netCents`, `weekEndDate`, `pickupOnly` ("true" when a rate con had only a pickup date).
 */
object ReceiptParsingEngine {
    private const val ISO_DAY_LENGTH = 10
    private const val CENTS_PER_DOLLAR = 100
    private const val MILLI_PER_UNIT = 1000

    fun read(
        text: String,
        kind: ReceiptKind,
        referenceMillis: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): ReceiptReading = when (kind) {
        ReceiptKind.DIESEL, ReceiptKind.DEF -> diesel(text, kind)
        ReceiptKind.LOAD -> load(text, referenceMillis, zone)
        ReceiptKind.PAYCHECK -> paycheck(text)
        ReceiptKind.UNKNOWN -> ReceiptReading(kind)
    }

    private class Builder(val kind: ReceiptKind) {
        val fields = linkedMapOf<String, String>()
        val confidence = linkedMapOf<String, FieldConfidence>()

        fun set(key: String, value: String?, level: FieldConfidence) {
            if (value.isNullOrEmpty()) return
            fields[key] = value
            confidence[key] = level
        }

        fun build() = ReceiptReading(kind, fields.toMap(), confidence.toMap())
    }

    private fun diesel(raw: String, kind: ReceiptKind): ReceiptReading {
        val out = Builder(kind)
        val text = foldDigitO(raw)
        val labeled = DieselTextParser.parse(text)
        val loose = DieselReceiptExtractor.extract(text)
        if (labeled != null) {
            out.set("totalCents", cents(labeled.totalAmount), FieldConfidence.HIGH)
            out.set("date", labeled.date?.take(ISO_DAY_LENGTH), FieldConfidence.HIGH)
        } else {
            out.set("totalCents", loose.totalAmount?.let(::cents), FieldConfidence.MEDIUM)
        }
        out.set("gallonsMilli", (labeled?.gallons ?: loose.gallons)?.let(::milli), FieldConfidence.MEDIUM)
        out.set("ppgMilli", (labeled?.pricePerGallon ?: loose.pricePerGallon)?.let(::milli), FieldConfidence.MEDIUM)
        return out.build()
    }

    private fun load(text: String, referenceMillis: Long, zone: ZoneId): ReceiptReading {
        val out = Builder(ReceiptKind.LOAD)
        val today = Instant.ofEpochMilli(referenceMillis).atZone(zone).toLocalDate()
        val pickup = PickupDateFinder.find(text, referenceMillis, today)
        val delivery = DeliveryDateFinder.find(text, referenceMillis, today)
        if (pickup.isBlank() && delivery.isBlank()) return out.build()
        val draft = pickup.ifBlank { today.toString() }
        val business = LoadBusinessDate.resolve(text, draft, referenceMillis, today)
        val level = if (business.pickupOnly) FieldConfidence.MEDIUM else FieldConfidence.HIGH
        out.set("date", business.date.take(ISO_DAY_LENGTH), level)
        if (business.pickupOnly) out.set("pickupOnly", "true", FieldConfidence.MEDIUM)
        return out.build()
    }

    private fun paycheck(text: String): ReceiptReading {
        val out = Builder(ReceiptKind.PAYCHECK)
        val parsed = PaycheckTextParser.parse(text) ?: return out.build()
        out.set("netCents", cents(parsed.netAmount), FieldConfidence.HIGH)
        out.set("grossCents", parsed.grossAmount?.let(::cents), FieldConfidence.HIGH)
        out.set("weekEndDate", parsed.weekEndDate?.take(ISO_DAY_LENGTH), FieldConfidence.HIGH)
        out.set("date", parsed.weekEndDate?.take(ISO_DAY_LENGTH), FieldConfidence.HIGH)
        return out.build()
    }

    private val letterOInNumber = Regex("""(?<=\d)[Oo](?=\d|[.,]\d|\b)""")

    /** OCR reads a zero as the letter O inside amounts (`1O0.000 GAL`, `$389.9O`). Same rule as iOS. */
    internal fun foldDigitO(text: String): String = letterOInNumber.replace(text, "0")

    internal fun cents(amount: Double): String? {
        if (amount <= 0) return null
        return (amount * CENTS_PER_DOLLAR).roundToLong().toString()
    }

    internal fun milli(value: Double): String? {
        if (value <= 0) return null
        return (value * MILLI_PER_UNIT).roundToLong().toString()
    }
}
