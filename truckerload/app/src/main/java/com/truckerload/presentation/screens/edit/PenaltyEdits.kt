package com.truckerload.presentation.screens.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.model.Penalty
import com.truckerload.domain.money.MoneyInput
import com.truckerload.presentation.components.formKeyboard
import com.truckerload.presentation.components.formKeyboardActions
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.BentoGlassTheme
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.utils.MoneyFormat

/** Add/remove penalties on the Edit screen (GB-137 area 2 #8, area 1 #11), like iOS EditLoadView. */
object PenaltyEdits {
    const val MAX_DESCRIPTION = 80

    /** The list with one more penalty, or null when the reason is blank or the amount is not positive. */
    fun add(list: List<Penalty>, loadId: String, description: String, amountText: String): List<Penalty>? {
        val amount = MoneyInput.parse(amountText)?.takeIf { it.isPositive() }
        val reason = description.trim().take(MAX_DESCRIPTION)
        return if (amount == null || reason.isEmpty()) null else list + Penalty(0, loadId, reason, amount)
    }

    fun remove(list: List<Penalty>, index: Int): List<Penalty> = list.filterIndexed { i, _ -> i != index }

    fun signature(list: List<Penalty>): String = list.joinToString(";") { it.description + ":" + it.amount.cents }
}

@Composable
fun EditPenaltiesSection(list: List<Penalty>, id: String, onEdit: (List<Penalty>) -> Unit, colors: TextFieldColors) {
    val tc = LocalTruckColors.current
    var reason by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.load_penalties), style = MaterialTheme.typography.titleMedium)
        list.forEachIndexed { index, penalty ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(penalty.description, modifier = Modifier.weight(1f))
                Text("-" + MoneyFormat.formatCurrency(penalty.amount, decimals = 2), color = tc.AccentExpense)
                IconButton(onClick = { onEdit(PenaltyEdits.remove(list, index)) }) {
                    Icon(
                        AppIcons.Close,
                        contentDescription = stringResource(R.string.edit_penalty_remove, penalty.description),
                    )
                }
            }
        }
        OutlinedTextField(
            value = reason,
            onValueChange = { reason = it.take(PenaltyEdits.MAX_DESCRIPTION) },
            label = { Text(stringResource(R.string.edit_penalty_reason)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = formKeyboard(KeyboardType.Text),
            keyboardActions = formKeyboardActions(),
            shape = RoundedCornerShape(BentoGlassTheme.CellRadius),
            colors = colors,
        )
        OutlinedTextField(
            value = amount,
            onValueChange = { amount = it },
            label = { Text(stringResource(R.string.edit_penalty_amount)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = formKeyboard(KeyboardType.Decimal),
            keyboardActions = formKeyboardActions(),
            shape = RoundedCornerShape(BentoGlassTheme.CellRadius),
            colors = colors,
        )
        val added = PenaltyEdits.add(list, id, reason, amount)
        OutlinedButton(
            onClick = {
                added?.let(onEdit)
                reason = ""
                amount = ""
            },
            enabled = added != null,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) { Text(stringResource(R.string.edit_penalty_add)) }
    }
}
