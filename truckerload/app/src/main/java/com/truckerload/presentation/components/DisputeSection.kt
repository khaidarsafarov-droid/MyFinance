package com.truckerload.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.model.Load
import com.truckerload.domain.money.Money
import com.truckerload.domain.money.MoneyInput
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.AppTextFieldDefaults
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.utils.MoneyFormat
import com.truckerload.utils.dateStringToUtcDatePickerMillis
import com.truckerload.utils.utcDatePickerMillisToDateString
import java.util.Calendar
import java.util.Locale
import com.truckerload.presentation.components.TlTextButton as TextButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Suppress("LongMethod")
fun DisputeSection(load: Load, onDisputeChanged: (Load) -> Unit, modifier: Modifier = Modifier) {
    val tc = LocalTruckColors.current
    var showDatePicker by remember { mutableStateOf(false) }
    val datePickerClicks = remember { MutableInteractionSource() }
    LaunchedEffect(datePickerClicks) {
        datePickerClicks.interactions.collect { interaction ->
            if (interaction is PressInteraction.Release) {
                showDatePicker = true
            }
        }
    }
    var amountText by remember(load.id) {
        mutableStateOf(formatDisputeAmountInput(load.disputeAmount))
    }
    // GB-137 area 2 #2: a typed but unsaved amount is kept when the driver leaves the section
    // (Back, Cancel load, closing the card) instead of being dropped silently.
    val latestText by rememberUpdatedState(amountText)
    val latestLoad by rememberUpdatedState(load)
    val latestOnChanged by rememberUpdatedState(onDisputeChanged)
    DisposableEffect(load.id) {
        onDispose {
            pendingDisputeAmount(latestText, latestLoad)?.let(latestOnChanged)
        }
    }

    if (showDatePicker) {
        val todayIso = remember {
            val today = Calendar.getInstance(Locale.US)
            "%04d-%02d-%02d".format(
                Locale.US,
                today.get(Calendar.YEAR),
                today.get(Calendar.MONTH) + 1,
                today.get(Calendar.DAY_OF_MONTH),
            )
        }
        val todayYear = todayIso.take(4).toInt()
        val initialMillis = dateStringToUtcDatePickerMillis(load.disputeResponseDate ?: todayIso)
            ?: System.currentTimeMillis()
        val yearForRange = load.disputeResponseDate?.take(4)?.toIntOrNull()
            ?: todayYear
        val dateState = rememberDatePickerState(
            initialSelectedDateMillis = initialMillis,
            yearRange = IntRange(yearForRange - 1, yearForRange + 2),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            colors = androidx.compose.material3.DatePickerDefaults.colors(
                containerColor = tc.CardBackground,
            ),
            confirmButton = {
                TextButton(
                    onClick = {
                        val selectedMillis = dateState.selectedDateMillis
                        if (selectedMillis != null) {
                            val date = utcDatePickerMillisToDateString(selectedMillis)
                            onDisputeChanged(
                                load.copy(
                                    isDispute = true,
                                    disputeResponseDate = date,
                                    disputeCompleted = false,
                                    disputeAmount = disputeAmountFrom(amountText, load.disputeAmount),
                                ),
                            )
                        }
                        showDatePicker = false
                    },
                ) { Text(stringResource(R.string.common_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        ) { DatePicker(state = dateState) }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.dispute_section_title),
            style = MaterialTheme.typography.titleMedium,
            color = tc.TextPrimary,
        )

        if (load.hadDispute) {
            DisputeBadge(
                label = stringResource(R.string.dispute_was_dispute),
                color = tc.Danger,
            )
            load.disputeResponseDate?.let { date ->
                Text(
                    text = stringResource(
                        R.string.dispute_response_date_label,
                        formatDisputeDate(date, LocalLocale.current.platformLocale),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = tc.TextSecondary,
                )
            }
            load.disputeAmount?.takeIf { it.isPositive() }?.let { amount ->
                val formatted = formatDisputeUsd(amount)
                Text(
                    text = stringResource(
                        if (load.disputeAmountApplied) {
                            R.string.dispute_amount_added
                        } else {
                            R.string.dispute_amount_not_added
                        },
                        formatted,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = tc.TextSecondary,
                )
            }
            CompletedDisputeCheckbox(
                checked = true,
                onCheckedChange = { completed ->
                    if (!completed) {
                        onDisputeChanged(
                            load.copy(
                                disputeCompleted = false,
                                updatedAt = System.currentTimeMillis(),
                            ),
                        )
                    }
                },
            )
            return@Column
        }

        var pendingClear by remember { mutableStateOf(false) }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(enabled = !load.disputeCompleted) {
                    if (load.isDispute) {
                        if (amountText.isNotBlank() || !load.disputeResponseDate.isNullOrBlank()) {
                            pendingClear = true
                        } else {
                            amountText = ""
                            onDisputeChanged(clearedDispute(load))
                        }
                    } else {
                        showDatePicker = true
                    }
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center,
            ) {
                Checkbox(
                    checked = load.isDispute,
                    onCheckedChange = { checked ->
                        if (checked) {
                            showDatePicker = true
                        } else if (amountText.isNotBlank() || !load.disputeResponseDate.isNullOrBlank()) {
                            pendingClear = true
                        } else {
                            amountText = ""
                            onDisputeChanged(clearedDispute(load))
                        }
                    },
                    enabled = !load.disputeCompleted,
                )
            }
            Text(
                text = stringResource(R.string.dispute_checkbox_label),
                style = MaterialTheme.typography.bodyLarge,
                color = tc.TextPrimary,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
        if (pendingClear) {
            AlertDialog(
                onDismissRequest = { pendingClear = false },
                title = { Text(stringResource(R.string.dispute_clear_confirm_title)) },
                text = { Text(stringResource(R.string.dispute_clear_confirm_body)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            pendingClear = false
                            amountText = ""
                            onDisputeChanged(clearedDispute(load))
                        },
                    ) { Text(stringResource(R.string.dispute_clear_confirm)) }
                },
                dismissButton = {
                    TextButton(onClick = { pendingClear = false }) {
                        Text(stringResource(R.string.common_cancel))
                    }
                },
            )
        }

        if (load.isActiveDispute) {
            DisputeBadge(
                label = stringResource(R.string.dispute_active),
                color = tc.Danger,
            )
            OutlinedTextField(
                value = formatDisputeDate(load.disputeResponseDate.orEmpty(), LocalLocale.current.platformLocale),
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.dispute_response_date_title)) },
                trailingIcon = {
                    IconButton(onClick = { showDatePicker = true }) {
                        Icon(AppIcons.Edit, contentDescription = stringResource(R.string.common_edit))
                    }
                },
                interactionSource = datePickerClicks,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        role = Role.Button
                        onClick {
                            showDatePicker = true
                            true
                        }
                    },
                colors = AppTextFieldDefaults.outlined(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { raw ->
                        amountText = raw.filter { it.isDigit() || it == '.' || it == ',' }
                    },
                    label = { Text(stringResource(R.string.dispute_amount_label)) },
                    prefix = { Text(MoneyFormat.currencySymbol) },
                    keyboardOptions = formKeyboard(KeyboardType.Decimal, done = true),
                    keyboardActions = formKeyboardActions(),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    colors = AppTextFieldDefaults.outlined(),
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier.size(48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Checkbox(
                            checked = load.disputeApplyToLoad,
                            onCheckedChange = { checked ->
                                onDisputeChanged(
                                    load.copy(
                                        disputeAmount = disputeAmountFrom(amountText, load.disputeAmount),
                                        disputeApplyToLoad = checked,
                                    ),
                                )
                            },
                        )
                    }
                    Text(
                        text = stringResource(R.string.dispute_apply_to_load),
                        style = MaterialTheme.typography.labelSmall,
                        color = tc.TextSecondary,
                    )
                }
            }
            if (amountText != formatDisputeAmountInput(load.disputeAmount)) {
                TextButton(
                    onClick = {
                        onDisputeChanged(load.copy(disputeAmount = disputeAmountFrom(amountText, load.disputeAmount)))
                    },
                ) { Text(stringResource(R.string.common_save)) }
            }
            CompletedDisputeCheckbox(
                checked = load.disputeCompleted,
                onCheckedChange = { completed ->
                    onDisputeChanged(
                        load.copy(
                            disputeCompleted = completed,
                            disputeAmount = disputeAmountFrom(amountText, load.disputeAmount),
                            updatedAt = System.currentTimeMillis(),
                        ),
                    )
                },
            )
        }
    }
}

@Composable
private fun CompletedDisputeCheckbox(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val tc = LocalTruckColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(48.dp),
            contentAlignment = Alignment.Center,
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = onCheckedChange,
            )
        }
        Text(
            text = stringResource(R.string.dispute_completed_checkbox),
            style = MaterialTheme.typography.bodyLarge,
            color = tc.TextPrimary,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
}

@Composable
fun DisputeBadge(label: String, color: Color, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = color,
        )
    }
}

internal fun parseDisputeMoney(raw: String): Money? = MoneyInput.parse(raw)?.takeIf { it.cents >= 0L }

/** Blank clears the amount; text that is not money keeps the saved amount; anything else is the new amount. */
internal fun disputeAmountFrom(text: String, saved: Money?): Money? {
    if (text.isBlank()) return null
    return parseDisputeMoney(text) ?: saved
}

/** The load to save when the section closes with an edited amount, or null when nothing changed. */
internal fun pendingDisputeAmount(text: String, load: Load): Load? {
    if (!load.isDispute || text == formatDisputeAmountInput(load.disputeAmount)) return null
    val amount = disputeAmountFrom(text, load.disputeAmount)
    return if (amount == load.disputeAmount) null else load.copy(disputeAmount = amount)
}

internal fun formatDisputeAmountInput(amount: Money?): String {
    if (amount == null) return ""
    return if (amount.cents % 100L == 0L) {
        (amount.cents / 100L).toString()
    } else {
        amount.formatPlain()
    }
}

internal fun formatDisputeUsd(amount: Money): String = if (amount.cents % 100L == 0L) {
    "$${amount.cents / 100L}"
} else {
    "$${amount.formatPlain()}"
}

internal fun clearedDispute(load: Load): Load = load.copy(
    isDispute = false,
    disputeResponseDate = null,
    disputeCompleted = false,
    disputeAmount = null,
    disputeApplyToLoad = false,
    disputeAmountApplied = false,
)
