package com.truckerload.presentation.screens.expenses

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.truckerload.R
import com.truckerload.domain.finance.ReimbStatus
import com.truckerload.domain.model.MiscExpense
import com.truckerload.presentation.components.TlTextButton
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.AppTypography
import com.truckerload.presentation.theme.BentoGlassCard
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.theme.pressScale
import com.truckerload.presentation.utils.MoneyFormat
import java.io.File

/** Swipe left to delete (with confirm); tap to edit. */
@Composable
fun SwipeableExpenseCard(
    expense: MiscExpense,
    loadRef: String?,
    receipt: ExpenseReceiptUi,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    onViewReceipt: (String) -> Unit,
    onReattach: () -> Unit,
    onRemoveReceipt: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tc = LocalTruckColors.current
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) onDelete()
            false
        },
    )
    SwipeToDismissBox(
        state = state,
        modifier = modifier,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(tc.Danger.copy(alpha = SWIPE_ALPHA))
                    .padding(end = 20.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(AppIcons.Delete, stringResource(R.string.common_delete), tint = Color.White)
            }
        },
    ) {
        MiscExpenseCard(expense, loadRef, receipt, onClick, onViewReceipt, onReattach, onRemoveReceipt)
    }
}

@Suppress("LongMethod")
@Composable
private fun MiscExpenseCard(
    expense: MiscExpense,
    loadRef: String?,
    receipt: ExpenseReceiptUi,
    onClick: () -> Unit,
    onViewReceipt: (String) -> Unit,
    onReattach: () -> Unit,
    onRemoveReceipt: () -> Unit,
) {
    val tc = LocalTruckColors.current
    val locale = LocalLocale.current.platformLocale
    BentoGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale()
            .minimumInteractiveComponentSize()
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Row(modifier = Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "${isoToDisplayDate(expense.date, locale)} · ${stringResource(expense.category.labelRes())}",
                    style = MaterialTheme.typography.titleSmall,
                    color = tc.TextPrimary,
                )
                if (expense.description.isNotBlank()) {
                    Text(expense.description, style = MaterialTheme.typography.bodyMedium, color = tc.TextSecondary)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!loadRef.isNullOrBlank()) Pill(loadRef, tc.AccentInfo)
                    if (expense.reimbStatus != ReimbStatus.NONE) {
                        val color = if (expense.reimbStatus == ReimbStatus.PENDING) tc.AccentWarning else tc.Success
                        Pill(stringResource(expense.reimbStatus.labelRes()), color)
                    }
                }
                if (!expense.receiptFileName.isNullOrBlank() && !receipt.onDisk) {
                    Text(
                        text = stringResource(R.string.expense_photo_missing),
                        style = MaterialTheme.typography.labelMedium,
                        color = tc.AccentWarning,
                    )
                    Row {
                        TlTextButton(onClick = onReattach) { Text(stringResource(R.string.expense_photo_reattach)) }
                        TlTextButton(onClick = onRemoveReceipt) {
                            Text(stringResource(R.string.misc_expense_receipt_remove), color = tc.AccentExpense)
                        }
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = MoneyFormat.formatCurrency(expense.amount, decimals = 2),
                    style = AppTypography.NumbersSmall,
                    color = if (expense.isOperatingCost) tc.AccentExpense else tc.TextSecondary,
                )
                val path = receipt.path
                if (path != null && receipt.onDisk) {
                    AsyncImage(
                        model = File(path),
                        contentDescription = stringResource(R.string.expense_view_receipt),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(THUMB_DP.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Image) { onViewReceipt(path) },
                    )
                }
            }
        }
    }
}

@Composable
private fun Pill(text: String, color: Color) {
    Surface(shape = RoundedCornerShape(PILL_PERCENT), color = color.copy(alpha = PILL_ALPHA)) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

private const val SWIPE_ALPHA = 0.85f
private const val PILL_ALPHA = 0.18f
private const val THUMB_DP = 48

private const val PILL_PERCENT = 50
