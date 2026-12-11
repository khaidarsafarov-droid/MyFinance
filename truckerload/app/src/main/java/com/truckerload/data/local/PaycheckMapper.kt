package com.truckerload.data.local

import com.truckerload.data.local.entities.PaycheckEntity
import com.truckerload.domain.model.Paycheck
import com.truckerload.domain.money.Money

fun PaycheckEntity.toDomain(): Paycheck =
    Paycheck(
        id = id,
        weekNumber = weekNumber,
        year = year,
        weekLabel = weekLabel,
        weekStartDate = weekStartDate,
        weekEndDate = weekEndDate,
        driverName = driverName,
        grossAmount = grossAmount?.let(Money::fromCents),
        netAmount = Money.fromCents(netAmount),
        rawExtractedText = rawExtractedText,
        sourceFileName = sourceFileName,
        addedAt = addedAt,
        sourceFilePath = sourceFilePath,
        company = company,
        notes = notes,
        depositDate = depositDate,
        deductions = deductions?.let(Money::fromCents),
        miles = miles,
        settlementDate = settlementDate,
    )

fun Paycheck.toEntity(): PaycheckEntity =
    PaycheckEntity(
        id = id,
        weekNumber = weekNumber,
        year = year,
        weekLabel = weekLabel,
        weekStartDate = weekStartDate,
        weekEndDate = weekEndDate,
        driverName = driverName,
        grossAmount = grossAmount?.cents,
        netAmount = netAmount.cents,
        rawExtractedText = rawExtractedText,
        sourceFileName = sourceFileName,
        addedAt = addedAt,
        sourceFilePath = sourceFilePath,
        company = company?.trim()?.takeIf { it.isNotEmpty() },
        notes = notes?.trim()?.takeIf { it.isNotEmpty() },
        // Never 0 in a new write: an unknown deposit date takes the write time.
        depositDate = depositDate.takeIf { it > 0L } ?: addedAt,
        deductions = deductions?.cents,
        miles = miles?.takeIf { it > 0.0 },
        settlementDate = settlementDate,
    )
