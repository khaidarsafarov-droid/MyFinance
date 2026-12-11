package com.truckerload.presentation.screens.expenses

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.expense.EXPENSE_PERIODS
import com.truckerload.domain.expense.ExpenseFilter
import com.truckerload.domain.finance.DateWindow
import com.truckerload.domain.finance.ExpenseCategory
import com.truckerload.domain.finance.ExpenseSummary
import com.truckerload.domain.finance.PeriodKind
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.AppTextFieldDefaults
import com.truckerload.presentation.theme.AppTypography
import com.truckerload.presentation.theme.BentoGlassCard
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.utils.MoneyFormat

/** Week | Month | YTD | All pills with a ‹ period › stepper (hidden on All). */
@Composable
fun ExpensePeriodBar(
    filter: ExpenseFilter,
    window: DateWindow,
    onSelect: (PeriodKind) -> Unit,
    onStep: (Int) -> Unit,
    kinds: List<PeriodKind> = EXPENSE_PERIODS,
    onTitleClick: (() -> Unit)? = null,
) {
    val tc = LocalTruckColors.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            kinds.forEach { kind ->
                FilterChip(
                    selected = kind == filter.kind,
                    onClick = { onSelect(kind) },
                    label = { Text(stringResource(kind.pillRes())) },
                    colors = goldChipColors(),
                )
            }
        }
        if (filter.kind != PeriodKind.ALL) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onStep(-1) }) {
                    Icon(AppIcons.ChevronLeft, stringResource(R.string.paycheck_period_previous), tint = tc.TextPrimary)
                }
                Text(
                    text = periodTitle(filter.kind, window),
                    style = MaterialTheme.typography.titleSmall,
                    color = tc.TextPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1f)
                        .let { m -> if (onTitleClick != null) m.clickable(onClick = onTitleClick) else m },
                )
                val nextEnabled = filter.offset < 0
                IconButton(onClick = { onStep(1) }, enabled = nextEnabled) {
                    Icon(
                        AppIcons.ChevronRight,
                        stringResource(R.string.paycheck_period_next),
                        tint = if (nextEnabled) tc.TextPrimary else tc.TextSecondary.copy(alpha = DISABLED_ALPHA),
                    )
                }
            }
        }
    }
}

@Composable
fun goldChipColors() = LocalTruckColors.current.let { tc ->
    FilterChipDefaults.filterChipColors(
        selectedContainerColor = tc.AccentPrimary,
        selectedLabelColor = tc.OnAccent,
        labelColor = tc.TextSecondary,
    )
}

/** "My cost" (status none) + "Total logged $X · N entries" + amber pending pill. */
@Composable
fun ExpenseHeroCard(summary: ExpenseSummary, pendingOnly: Boolean, onPendingClick: () -> Unit) {
    val tc = LocalTruckColors.current
    BentoGlassCard(modifier = Modifier.fillMaxWidth(), borderColor = tc.AccentPrimary.copy(alpha = BORDER_ALPHA)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                stringResource(R.string.expense_hero_my_cost),
                style = MaterialTheme.typography.bodyMedium,
                color = tc.TextSecondary,
            )
            Text(
                text = MoneyFormat.formatCurrency(summary.myCostCents / CENTS, decimals = 2),
                style = AppTypography.NumbersLarge,
                color = tc.TextGold,
            )
            Text(
                text = stringResource(
                    R.string.expense_hero_total_logged,
                    MoneyFormat.formatCurrency(summary.totalLoggedCents / CENTS, decimals = 2),
                    pluralStringResource(R.plurals.expense_entries, summary.entryCount, summary.entryCount),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = tc.TextSecondary,
            )
            if (summary.pendingCents > 0L) {
                Surface(
                    onClick = onPendingClick,
                    shape = RoundedCornerShape(PILL_PERCENT),
                    color = tc.AccentWarning.copy(alpha = if (pendingOnly) SELECTED_ALPHA else PILL_ALPHA),
                ) {
                    Text(
                        text = stringResource(
                            R.string.expense_pending_pill,
                            MoneyFormat.formatCurrency(summary.pendingCents / CENTS, decimals = 2),
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (pendingOnly) tc.OnAccent else tc.AccentWarning,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun ExpenseCategoryChips(selected: ExpenseCategory?, onSelect: (ExpenseCategory?) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = selected == null,
            onClick = { onSelect(null) },
            label = { Text(stringResource(R.string.expense_cat_all)) },
            colors = goldChipColors(),
        )
        ExpenseCategory.entries.forEach { cat ->
            FilterChip(
                selected = cat == selected,
                onClick = { onSelect(if (cat == selected) null else cat) },
                label = { Text(stringResource(cat.labelRes())) },
                colors = goldChipColors(),
            )
        }
    }
}

@Composable
fun ExpenseSearchField(query: String, onQuery: (String) -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = onQuery,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        leadingIcon = { Icon(AppIcons.Search, contentDescription = null) },
        placeholder = { Text(stringResource(R.string.expense_search_hint)) },
        colors = AppTextFieldDefaults.outlined(),
    )
}

private const val CENTS = 100.0
private const val DISABLED_ALPHA = 0.4f
private const val BORDER_ALPHA = 0.6f
private const val PILL_ALPHA = 0.18f
private const val SELECTED_ALPHA = 1f

private const val PILL_PERCENT = 50
