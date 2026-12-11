package com.truckerload.domain.finance

import com.truckerload.domain.model.Diesel
import com.truckerload.domain.model.Load
import com.truckerload.domain.model.MaintenanceArchiveEntry
import com.truckerload.domain.model.MiscExpense
import com.truckerload.domain.model.Paycheck
import com.truckerload.domain.model.effectiveFinishDate
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/** App models -> [FinanceMetrics] inputs. Each record keeps its own business date. */
object FinanceRecordMappers {
    private const val ISO_LEN = 10

    fun load(load: Load): FinLoad = FinLoad(
        id = load.id,
        tripId = load.tripId,
        loadDate = load.date.take(ISO_LEN),
        deliveryDate = load.effectiveFinishDate(),
        rateCents = load.totalRate.cents,
        loadedMiles = load.totalMiles.coerceAtLeast(0.0),
        deadheadMiles = load.deadheadMiles.coerceAtLeast(0.0),
        penaltiesCents = load.penalties.sumOf { it.amount.cents },
    )

    fun fuel(diesel: Diesel): FinFuel = FinFuel(
        id = diesel.id.toString(),
        fillDate = diesel.businessDate,
        addedAtMs = diesel.addedAt,
        totalCents = diesel.totalAmount.cents,
        gallons = diesel.gallons,
    )

    fun expense(expense: MiscExpense): FinExpense = FinExpense(
        id = expense.id.toString(),
        date = expense.date,
        amountCents = expense.amount.cents,
        category = expense.category,
        reimbStatus = expense.reimbStatus,
        loadId = expense.loadId,
    )

    fun maintenance(entry: MaintenanceArchiveEntry): FinMaintenance = FinMaintenance(
        id = entry.id.toString(),
        serviceDate = entry.serviceDate.take(ISO_LEN),
        amountCents = entry.amount.cents,
    )

    /** Work-week END date; the pay date only when that is unreadable (salary spec). */
    fun paycheck(paycheck: Paycheck, zone: ZoneId = ZoneId.systemDefault()): FinPaycheck = FinPaycheck(
        id = paycheck.id.toString(),
        weekEndDate = FinanceDates.parseIso(paycheck.weekEndDate.take(ISO_LEN))?.toString()
            ?: Instant.ofEpochMilli(paycheck.payDateMillis).atZone(zone).toLocalDate().toString(),
        netCents = paycheck.netAmount.cents,
        grossCents = paycheck.grossAmount?.cents,
        depositDate = paycheck.depositDate.takeIf { it > 0L }
            ?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate().toString() },
        // Stored at 12:00 UTC, so the UTC calendar day is the settlement day everywhere.
        settlementDate = paycheck.settlementDate?.takeIf { it > 0L }
            ?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString() },
    )

    fun records(
        loads: List<Load>,
        diesel: List<Diesel>,
        expenses: List<MiscExpense>,
        maintenance: List<MaintenanceArchiveEntry>,
        paychecks: List<Paycheck>,
    ): FinanceRecords = FinanceRecords(
        loads = loads.map(::load),
        fuel = diesel.map(::fuel),
        expenses = expenses.map(::expense),
        maintenance = maintenance.map(::maintenance),
        paychecks = paychecks.map { paycheck(it) },
    )
}
