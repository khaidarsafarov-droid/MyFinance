package com.truckerload.presentation.screens.goal

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.goal.GoalHeadline
import com.truckerload.presentation.components.DashboardPremiumTag
import com.truckerload.presentation.components.formKeyboard
import com.truckerload.presentation.components.formKeyboardActions
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.AppSwitchDefaults
import com.truckerload.presentation.theme.AppTextFieldDefaults
import com.truckerload.presentation.theme.LocalBrandPalette
import com.truckerload.presentation.theme.UiDimens
import com.truckerload.presentation.utils.MoneyFormat
import com.truckerload.presentation.components.TlButton as Button
import com.truckerload.presentation.components.TlOutlinedButton as OutlinedButton

@Composable
internal fun WeeklyGoalEditForm(
    goalInput: String,
    goalError: GoalInputError?,
    isSavingGoal: Boolean,
    suggestedGoals: List<Double>,
    onGoalInputChange: (String) -> Unit,
    onSaveGoal: () -> Unit,
    onCancelEdit: () -> Unit,
    onSuggestedGoal: (Double) -> Unit,
    modifier: Modifier = Modifier,
    fixedCostsInput: String = "",
    onFixedCostsChange: (String) -> Unit = {},
    fixedCostsLocked: Boolean = false,
    onFixedCostsLocked: () -> Unit = {},
    nudges: GoalNudgeToggle? = null,
) {
    val formEnabled = !isSavingGoal
    Column(modifier = modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = goalInput,
            onValueChange = onGoalInputChange,
            modifier = Modifier.fillMaxWidth(),
            enabled = formEnabled,
            label = { Text(stringResource(R.string.goal_target_amount)) },
            prefix = { Text(MoneyFormat.currencySymbol) },
            keyboardOptions = formKeyboard(KeyboardType.Decimal, done = true),
        keyboardActions = formKeyboardActions(),
            isError = goalError != null,
            supportingText = goalError?.let { error -> { Text(goalInputErrorText(error)) } },
            colors = AppTextFieldDefaults.outlined(),
            singleLine = true,
        )
        SuggestedGoalRow(
            suggestedGoals = suggestedGoals,
            onSuggestedGoal = onSuggestedGoal,
            enabled = formEnabled,
        )
        if (fixedCostsLocked) {
            LockedFixedCostsField(enabled = formEnabled, onOpen = onFixedCostsLocked)
        } else {
            FixedCostsField(
                value = fixedCostsInput,
                onValueChange = onFixedCostsChange,
                enabled = formEnabled,
            )
        }
        nudges?.let { NudgeSwitchRow(it, enabled = formEnabled) }
        GoalEditActions(
            isSavingGoal = isSavingGoal,
            onCancelEdit = onCancelEdit,
            onSaveGoal = onSaveGoal,
        )
    }
}

@Composable
private fun goalInputErrorText(error: GoalInputError): String = stringResource(
    when (error) {
        GoalInputError.EnterAmount -> R.string.goal_error_enter_amount
        GoalInputError.NotPositive -> R.string.goal_error_positive
        GoalInputError.SaveFailed -> R.string.p0_goal_error_save
    },
)

@Composable
private fun GoalEditActions(isSavingGoal: Boolean, onCancelEdit: () -> Unit, onSaveGoal: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedButton(
            onClick = onCancelEdit,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            enabled = !isSavingGoal,
        ) {
            Text(stringResource(R.string.common_cancel))
        }
        Button(
            onClick = onSaveGoal,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            enabled = !isSavingGoal,
        ) {
            if (isSavingGoal) SavingIndicator() else Text(stringResource(R.string.common_save))
        }
    }
}

/** White on the navy save button, dark gold ink on the light one, with a gold track. */
@Composable
private fun SavingIndicator() {
    val brand = LocalBrandPalette.current
    val onPaleButton = brand.onPrimary == Color.White
    CircularProgressIndicator(
        modifier = Modifier.size(UiDimens.IconInline),
        strokeWidth = 2.dp,
        color = if (onPaleButton) brand.goldOnGold else Color.White,
        trackColor = brand.goldStart,
    )
}

/** Optional weekly truck, trailer and insurance costs for the breakeven mark. */
@Composable
private fun FixedCostsField(value: String, onValueChange: (String) -> Unit, enabled: Boolean) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        enabled = enabled,
        label = { Text(stringResource(R.string.goal_fixed_costs_label)) },
        prefix = { Text(MoneyFormat.currencySymbol) },
        keyboardOptions = formKeyboard(KeyboardType.Decimal, done = true),
            keyboardActions = formKeyboardActions(),
        supportingText = { Text(stringResource(R.string.goal_fixed_costs_hint)) },
        colors = AppTextFieldDefaults.outlined(),
        singleLine = true,
    )
}

/** Free drivers see the field, but only Premium can edit the breakeven costs. */
@Composable
private fun LockedFixedCostsField(enabled: Boolean, onOpen: () -> Unit) {
    val brand = LocalBrandPalette.current
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .heightIn(min = 56.dp)
            .clip(shape)
            .border(1.dp, brand.goldStart, shape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClickLabel = stringResource(R.string.goal_premium_teaser_action),
                onClick = onOpen,
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            AppIcons.Lock,
            contentDescription = null,
            tint = brand.goldStart,
            modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                text = stringResource(R.string.goal_fixed_costs_label),
                color = brand.textPrimary,
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = stringResource(R.string.goal_fixed_costs_hint),
                color = brand.textSecondary,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        DashboardPremiumTag(locked = true)
    }
}

@Composable
private fun SuggestedGoalRow(suggestedGoals: List<Double>, onSuggestedGoal: (Double) -> Unit, enabled: Boolean) {
    val brand = LocalBrandPalette.current
    if (suggestedGoals.isNotEmpty()) {
        Text(
            text = stringResource(R.string.ux_goal_suggested_label),
            style = MaterialTheme.typography.labelMedium,
            color = brand.textSecondary,
            modifier = Modifier.padding(top = 10.dp),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            suggestedGoals.take(3).forEach { amount ->
                OutlinedButton(
                    onClick = { onSuggestedGoal(amount) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    enabled = enabled,
                ) {
                    Text(
                        text = GoalHeadline.compactGoal(amount),
                        maxLines = 1,
                        softWrap = false,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

/** Thursday / Saturday goal reminders switch (GB-73 P3). */
internal data class GoalNudgeToggle(val on: Boolean, val onChange: (Boolean) -> Unit)

@Composable
private fun NudgeSwitchRow(toggle: GoalNudgeToggle, enabled: Boolean) {
    val brand = LocalBrandPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .heightIn(min = 48.dp)
            .toggleable(
                value = toggle.on,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = toggle.onChange,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            val title = stringResource(R.string.goal_nudge_toggle)
            Text(title, style = MaterialTheme.typography.bodyMedium, color = brand.textPrimary)
            Text(
                stringResource(R.string.goal_nudge_toggle_hint),
                style = MaterialTheme.typography.bodySmall,
                color = brand.textSecondary,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = toggle.on,
            onCheckedChange = null,
            enabled = enabled,
            colors = AppSwitchDefaults.colors(),
        )
    }
}
