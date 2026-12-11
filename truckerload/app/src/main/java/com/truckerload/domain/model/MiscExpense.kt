package com.truckerload.domain.model

import com.truckerload.domain.finance.ExpenseCategory
import com.truckerload.domain.finance.ReimbStatus
import com.truckerload.domain.money.Money

/** A driver road expense that is not diesel, paycheck, maintenance or a load penalty. */
data class MiscExpense(
    val id: Int = 0,
    val amount: Money,
    val description: String,
    /** Business date `yyyy-MM-dd`. */
    val date: String,
    /** Bare receipt file name (resolved by the receipt store), or null. */
    val receiptFileName: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val category: ExpenseCategory = ExpenseCategory.OTHER,
    val reimbStatus: ReimbStatus = ReimbStatus.NONE,
    val loadId: String? = null,
) {
    /** Counts toward Est. Operating Net, Tax and Goal (out-of-pocket). */
    val isOperatingCost: Boolean get() = reimbStatus == ReimbStatus.NONE
}
