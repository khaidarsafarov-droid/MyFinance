package com.truckerload.data.local

import com.truckerload.data.local.entities.MiscExpenseEntity
import com.truckerload.domain.finance.ExpenseCategory
import com.truckerload.domain.finance.FinanceDates
import com.truckerload.domain.finance.ReimbStatus
import com.truckerload.domain.model.MiscExpense
import com.truckerload.domain.money.Money

fun MiscExpenseEntity.toDomain(): MiscExpense =
    MiscExpense(
        id = id,
        amount = Money.fromCents(amount),
        description = description,
        date = date,
        receiptFileName = FinanceDates.receiptName(receiptFileName),
        createdAt = createdAt,
        updatedAt = updatedAt,
        category = ExpenseCategory.fromKey(category),
        reimbStatus = ReimbStatus.fromKey(reimbStatus),
        loadId = loadId?.takeIf { it.isNotBlank() },
    )

fun MiscExpense.toEntity(): MiscExpenseEntity =
    MiscExpenseEntity(
        id = id,
        amount = amount.cents,
        description = description,
        date = date,
        receiptPhotoPath = receiptFileName,
        createdAt = createdAt,
        updatedAt = updatedAt,
        category = category.key,
        reimbStatus = reimbStatus.key,
        loadId = loadId,
        receiptFileName = receiptFileName,
    )
