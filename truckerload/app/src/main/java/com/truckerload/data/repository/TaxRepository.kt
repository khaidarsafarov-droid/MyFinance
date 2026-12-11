package com.truckerload.data.repository

import com.truckerload.data.local.AppDatabase
import com.truckerload.data.local.entities.TaxPaymentEntity
import com.truckerload.data.local.entities.TaxProfileEntity
import com.truckerload.data.preferences.TaxProfileStore
import com.truckerload.domain.tax.DriverType
import com.truckerload.domain.tax.FilingStatus
import com.truckerload.domain.tax.QuarterlyMode
import com.truckerload.domain.tax.TaxPayment
import com.truckerload.domain.tax.TaxSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import org.json.JSONObject
import java.util.UUID

/** Tax profile (single row) and recorded 1040-ES payments. */
class TaxRepository(
    private val db: AppDatabase,
    /** Stage-1 preferences; copied into Room once, then cleared. */
    private val legacy: TaxProfileStore? = null,
) {
    private val dao get() = db.taxDao()

    fun observeSettings(): Flow<TaxSettings> = dao.observeProfile()
        .onStart { seedFromLegacy() }
        .map { it?.let(TaxProfileCodec::toSettings) ?: TaxSettings() }

    suspend fun settings(): TaxSettings = dao.getProfile()?.let(TaxProfileCodec::toSettings) ?: TaxSettings()

    suspend fun updateSettings(transform: (TaxSettings) -> TaxSettings) {
        dao.upsertProfile(TaxProfileCodec.toEntity(transform(settings())))
    }

    fun observePayments(): Flow<List<TaxPayment>> {
        val rows = dao.observePayments()
        return rows.map { list -> list.map(TaxProfileCodec::toPayment) }
    }

    suspend fun allPayments(): List<TaxPayment> = dao.getAllPayments().map(TaxProfileCodec::toPayment)

    suspend fun savePayment(payment: TaxPayment) {
        val id = payment.id.ifBlank { UUID.randomUUID().toString() }
        dao.upsertPayment(TaxProfileCodec.toEntity(payment.copy(id = id)))
    }

    suspend fun deletePayment(id: String) = dao.deletePayment(id)

    @Suppress("ReturnCount")
    private suspend fun seedFromLegacy() {
        val store = legacy ?: return
        if (dao.getProfile() != null) return
        val old = store.profile.value
        if (old.driverType == null && old.allowNetFallback == null && old.filingStatus == FilingStatus.SINGLE) return
        dao.upsertProfile(
            TaxProfileCodec.toEntity(
                TaxSettings(
                    driverType = old.driverType,
                    filingStatus = old.filingStatus,
                    allowNetFallback = old.allowNetFallback,
                ),
            ),
        )
        store.clear()
    }
}

/** Room / backup mapping; prior-year maps are JSON objects keyed by year (`{"2025": 1800000}`). */
object TaxProfileCodec {

    fun toSettings(row: TaxProfileEntity): TaxSettings = TaxSettings(
        driverType = DriverType.fromKey(row.driverType),
        filingStatus = FilingStatus.fromKey(row.filingStatus),
        allowNetFallback = row.allowNetFallback,
        quarterlyMode = QuarterlyMode.fromKey(row.quarterlyMode),
        priorYearTaxCentsByYear = decodeLongs(row.priorYearTaxCentsByYear),
        priorYearHighAgiByYear = decodeBooleans(row.priorYearHighAgiByYear),
    )

    fun toEntity(s: TaxSettings): TaxProfileEntity = TaxProfileEntity(
        driverType = s.driverType?.key,
        filingStatus = s.filingStatus.key,
        allowNetFallback = s.allowNetFallback,
        quarterlyMode = s.quarterlyMode.key,
        priorYearTaxCentsByYear = JSONObject(s.priorYearTaxCentsByYear.mapKeys { it.key.toString() }).toString(),
        priorYearHighAgiByYear = JSONObject(s.priorYearHighAgiByYear.mapKeys { it.key.toString() }).toString(),
    )

    fun toPayment(row: TaxPaymentEntity) = TaxPayment(
        id = row.id,
        taxYear = row.taxYear,
        quarter = row.quarter,
        amountCents = row.amountCents,
        paidDate = row.paidDate,
        confirmationNote = row.confirmationNote,
    )

    fun toEntity(p: TaxPayment) = TaxPaymentEntity(
        id = p.id,
        taxYear = p.taxYear,
        quarter = p.quarter,
        amountCents = p.amountCents,
        paidDate = p.paidDate,
        confirmationNote = p.confirmationNote,
    )

    private fun decodeLongs(raw: String): Map<Int, Long> = runCatching {
        val o = JSONObject(raw)
        o.keys().asSequence().mapNotNull { k -> k.toIntOrNull()?.let { it to o.getLong(k) } }.toMap()
    }.getOrDefault(emptyMap())

    private fun decodeBooleans(raw: String): Map<Int, Boolean> = runCatching {
        val o = JSONObject(raw)
        o.keys().asSequence().mapNotNull { k -> k.toIntOrNull()?.let { it to o.getBoolean(k) } }.toMap()
    }.getOrDefault(emptyMap())
}
