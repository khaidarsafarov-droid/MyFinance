package com.truckerload.presentation.screens.expenses

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import com.truckerload.R
import com.truckerload.domain.finance.DateWindow
import com.truckerload.domain.finance.ExpenseCategory
import com.truckerload.domain.finance.PeriodKind
import com.truckerload.domain.finance.ReimbStatus
import com.truckerload.utils.formatUsOrderWeekRange
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@StringRes
fun ExpenseCategory.labelRes(): Int = when (this) {
    ExpenseCategory.TOLLS -> R.string.expense_cat_tolls
    ExpenseCategory.SCALES -> R.string.expense_cat_scales
    ExpenseCategory.PARKING -> R.string.expense_cat_parking
    ExpenseCategory.LUMPER -> R.string.expense_cat_lumper
    ExpenseCategory.WASH -> R.string.expense_cat_wash
    ExpenseCategory.SUPPLIES -> R.string.expense_cat_supplies
    ExpenseCategory.SHOWERS -> R.string.expense_cat_showers
    ExpenseCategory.OTHER -> R.string.expense_cat_other
}

@StringRes
fun ReimbStatus.labelRes(): Int = when (this) {
    ReimbStatus.NONE -> R.string.expense_status_none
    ReimbStatus.PENDING -> R.string.expense_status_pending
    ReimbStatus.REIMBURSED -> R.string.expense_status_reimbursed
}

@StringRes
fun PeriodKind.pillRes(): Int = when (this) {
    PeriodKind.WEEK -> R.string.numbers_period_week
    PeriodKind.TWELVE_WEEKS -> R.string.numbers_period_12wk
    PeriodKind.MONTH -> R.string.numbers_period_month
    PeriodKind.QUARTER -> R.string.numbers_period_quarter
    PeriodKind.YTD -> R.string.numbers_period_ytd
    PeriodKind.ALL -> R.string.numbers_period_all
}

/** Stepper / empty-state title: "Dec 2026", "Dec 7 – Dec 13", "Q4 2026", "2026 YTD", "All time". */
@Composable
fun periodTitle(kind: PeriodKind, window: DateWindow): String {
    val locale = LocalLocale.current.platformLocale
    return when (kind) {
        PeriodKind.MONTH -> window.start.format(DateTimeFormatter.ofPattern("LLL yyyy", locale))
            .replaceFirstChar { it.titlecase(locale) }

        PeriodKind.QUARTER -> stringResource(
            R.string.numbers_quarter_title,
            (window.start.monthValue - 1) / MONTHS_PER_QUARTER + 1,
            window.start.year,
        )

        PeriodKind.YTD -> if (window.start.year == LocalDate.now().year) {
            stringResource(R.string.numbers_ytd_title, window.start.year)
        } else {
            window.start.year.toString()
        }

        PeriodKind.ALL -> stringResource(R.string.numbers_period_all_title)

        PeriodKind.WEEK, PeriodKind.TWELVE_WEEKS -> formatUsOrderWeekRange(window.startIso, window.endIso)
    }
}

private const val MONTHS_PER_QUARTER = 3
