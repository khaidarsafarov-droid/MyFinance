@file:Suppress("ktlint", "MaxLineLength")

package com.truckerload.presentation.screens.tax

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import com.truckerload.presentation.motion.DepthModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.money.Money
import com.truckerload.domain.money.MoneyInput
import com.truckerload.domain.tax.QuarterStatus
import com.truckerload.domain.tax.QuarterlyPlan
import com.truckerload.domain.tax.TaxPayment
import com.truckerload.presentation.components.LoadCalendarWithDots
import com.truckerload.presentation.components.TlButton
import com.truckerload.presentation.components.TlTextButton
import com.truckerload.presentation.components.formKeyboard
import com.truckerload.presentation.components.formKeyboardActions
import com.truckerload.presentation.theme.AppTextFieldDefaults
import com.truckerload.presentation.theme.LocalTruckColors
import java.time.LocalDate

private const val QUARTER_COUNT = 4

/** Records a 1040-ES payment for the selected year and lists the ones already saved. */
@Suppress("LongMethod")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RecordPaymentSheet(
    taxYear: Int,
    plan: QuarterlyPlan?,
    payments: List<TaxPayment>,
    onSave: (quarter: Int, amountCents: Long, paidDate: LocalDate, note: String) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val tc = LocalTruckColors.current
    val suggested = plan?.quarters?.firstOrNull { it.status == QuarterStatus.PAST_DUE || it.status == QuarterStatus.DUE }
    var quarter by remember { mutableIntStateOf(suggested?.quarter ?: 1) }
    var amount by remember { mutableStateOf(suggested?.owedCents?.takeIf { it > 0 }?.let { MoneyInput.format(Money(it)) }.orEmpty()) }
    var date by remember { mutableStateOf(LocalDate.now().toString()) }
    var note by remember { mutableStateOf("") }
    var invalid by remember { mutableStateOf(false) }
    DepthModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.tax_payment_title, taxYear), style = MaterialTheme.typography.titleLarge, color = tc.TextPrimary)
            Text(stringResource(R.string.tax_payment_quarter), style = MaterialTheme.typography.titleSmall, color = tc.TextPrimary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (q in 1..QUARTER_COUNT) {
                    FilterChip(selected = quarter == q, onClick = { quarter = q }, label = { Text("Q$q") })
                }
            }
            PaymentField(amount, { amount = it }, stringResource(R.string.tax_payment_amount), KeyboardType.Decimal)
            PaymentField(date, { date = it }, stringResource(R.string.tax_payment_date), KeyboardType.Number)
            PaymentField(note, { note = it }, stringResource(R.string.tax_payment_note), KeyboardType.Text)
            if (invalid) {
                Text(stringResource(R.string.tax_payment_invalid), style = MaterialTheme.typography.bodySmall, color = tc.AccentExpense)
            }
            TlButton(
                onClick = {
                    val cents = MoneyInput.parse(amount)?.cents?.takeIf { it > 0 }
                    val day = paymentDateOrNull(date)
                    invalid = cents == null || day == null
                    if (cents != null && day != null) {
                        onSave(quarter, cents, day, note)
                        amount = ""
                        note = ""
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.tax_payment_save)) }
            RecordedPayments(taxYear, payments, onDelete)
        }
    }
}

@Composable
private fun PaymentField(value: String, onChange: (String) -> Unit, label: String, keyboard: KeyboardType) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        keyboardOptions = formKeyboard(keyboard, done = true),
        keyboardActions = formKeyboardActions(),
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        colors = AppTextFieldDefaults.outlined(),
    )
}

@Composable
private fun RecordedPayments(taxYear: Int, payments: List<TaxPayment>, onDelete: (String) -> Unit) {
    if (payments.isEmpty()) return
    val tc = LocalTruckColors.current
    Text(
        stringResource(R.string.tax_payments_recorded, taxYear),
        style = MaterialTheme.typography.titleSmall,
        color = tc.TextPrimary,
        modifier = Modifier.padding(top = 8.dp),
    )
    payments.sortedWith(compareBy({ it.quarter }, { it.paidDate })).forEach { p ->
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.tax_payment_row, p.quarter, p.paidDate, money(p.amountCents)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = tc.TextPrimary,
                )
                if (p.confirmationNote.isNotBlank()) {
                    Text(p.confirmationNote, style = MaterialTheme.typography.bodySmall, color = tc.TextSecondary)
                }
            }
            TlTextButton(onClick = { onDelete(p.id) }) { Text(stringResource(R.string.tax_payment_delete)) }
        }
    }
}

/** Per-diem day editor (was an inline card): tap a day to add or remove it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PerDiemCalendarSheet(
    uiState: TaxTrackerUiState,
    onToggle: (String) -> Unit,
    onMonthChange: (Int, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val tc = LocalTruckColors.current
    DepthModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.tax_per_diem_calendar_title), style = MaterialTheme.typography.titleLarge, color = tc.TextPrimary)
            Text(
                stringResource(R.string.tax_per_diem_calendar_subtitle, uiState.perDiemDays, money(uiState.perDiemCents)),
                style = MaterialTheme.typography.bodySmall,
                color = tc.TextSecondary,
            )
            Text(stringResource(R.string.tax_per_diem_calendar_hint), style = MaterialTheme.typography.labelSmall, color = tc.TextLabel)
            if (uiState.isLoading && uiState.perDiemDates.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                LoadCalendarWithDots(
                    year = uiState.year,
                    month = uiState.calendarMonth,
                    datesWithLoads = uiState.perDiemDates,
                    selectedDate = null,
                    onDateSelect = onToggle,
                    onMonthChange = onMonthChange,
                    showWeekSpills = false,
                )
            }
            TlButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.tax_profile_done))
            }
        }
    }
}
