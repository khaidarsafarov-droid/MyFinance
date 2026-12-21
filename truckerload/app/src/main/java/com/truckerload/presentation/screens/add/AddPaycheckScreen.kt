package com.truckerload.presentation.screens.add

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.domain.parser.DecimalInput
import com.truckerload.domain.share.ShareImportDestination
import com.truckerload.presentation.components.TlOutlinedButton
import com.truckerload.presentation.components.blurGate
import com.truckerload.presentation.components.errorSupport
import com.truckerload.presentation.components.formKeyboard
import com.truckerload.presentation.components.formKeyboardActions
import com.truckerload.presentation.components.rememberBlurGate
import com.truckerload.presentation.components.rememberFormBack
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.screens.paycheck.PaycheckDetailInputs
import com.truckerload.presentation.theme.AppTextFieldDefaults
import com.truckerload.presentation.theme.AppTypography
import com.truckerload.presentation.theme.BentoGlassCard
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.theme.UiDimens
import com.truckerload.presentation.utils.MoneyFormat
import com.truckerload.share.ShareHandoffEffect
import com.truckerload.share.SmartImportBanner
import com.truckerload.share.contentUri
import com.truckerload.utils.FieldErrors
import com.truckerload.utils.dateStringToUtcDatePickerMillis
import com.truckerload.utils.formatDateTimeForDisplay
import com.truckerload.utils.formatIsoDate
import com.truckerload.utils.getWeekRange
import com.truckerload.presentation.components.TlTextButton as TextButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Suppress("LongMethod")
fun AddPaycheckScreen(onSaved: () -> Unit, onBack: () -> Unit) {
    val tc = LocalTruckColors.current
    val context = LocalContext.current
    val viewModel: AddPaycheckViewModel = hiltViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ShareHandoffEffect(ShareImportDestination.ADD_PAYCHECK) { files ->
        val file = files.firstOrNull() ?: return@ShareHandoffEffect
        val uri = file.contentUri(context) ?: return@ShareHandoffEffect
        viewModel.importFile(uri, file.mime)
    }
    val requestBack = rememberFormBack(isDirty = uiState.isDirty, onBack = onBack)
    val amountGate = rememberBlurGate()
    val amountFocus = remember { FocusRequester() }
    val amountError = FieldErrors.amountRes(uiState.amountText)
    val showAmountError = amountGate.visibleRes(amountError, uiState.showFieldErrors)
    LaunchedEffect(uiState.fieldErrorNonce) {
        if (uiState.fieldErrorNonce == 0) return@LaunchedEffect
        if (amountError != null) runCatching { amountFocus.requestFocus() }
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    val (_, _, weekLabel) = getWeekRange(uiState.weekNumber, uiState.year)
    val fileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importFile(uri, null)
        }
    }

    LaunchedEffect(uiState.saved) {
        if (uiState.saved) {
            viewModel.clearSaved()
            onSaved()
        }
    }

    if (showDatePicker) {
        JournalDatePickerDialog(
            recordedAtMillis = uiState.recordedAtMillis,
            initialDateMillis = dateStringToUtcDatePickerMillis(formatIsoDate(uiState.recordedAtMillis))
                ?: uiState.recordedAtMillis,
            onDismiss = { showDatePicker = false },
            onConfirm = viewModel::setRecordedDate,
            openTimePickerAfterConfirm = true,
            onOpenTimePicker = { showTimePicker = true },
        )
    }
    if (showTimePicker) {
        JournalTimePickerDialog(
            recordedAtMillis = uiState.recordedAtMillis,
            onDismiss = { showTimePicker = false },
            onConfirm = viewModel::setRecordedTime,
        )
    }
    uiState.pendingDuplicate?.let { prompt ->
        PaycheckDuplicateDialog(
            prompt = prompt,
            onAddAnyway = viewModel::confirmAddAnyway,
            onReplace = viewModel::confirmReplace,
            onCancel = viewModel::cancelReplace,
        )
    }
    if (uiState.showSaveDialog) {
        JournalSaveConfirmDialog(
            onDismiss = viewModel::dismissSaveDialog,
            onSave = viewModel::save,
            saveEnabled = !uiState.isSaving,
            onEditDateTime = { showDatePicker = true },
            dateTimeLabel = formatDateTimeForDisplay(uiState.recordedAtMillis),
        ) {
            val previewAmount = DecimalInput.parse(uiState.amountText)
            if (previewAmount != null) {
                Text(
                    MoneyFormat.formatCurrency(previewAmount, decimals = 2),
                    style = AppTypography.HeroNumber,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            uiState.sourceFileName?.let { name ->
                Text(
                    stringResource(R.string.add_paycheck_file_name, name),
                    style = MaterialTheme.typography.bodySmall,
                    color = tc.AccentPrimary,
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .clickable { viewModel.openImportedFile(context) },
                )
            }
            uiState.error?.let {
                Text(
                    it,
                    color = tc.AccentExpense,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }

    JournalEntryScaffold(
        title = stringResource(R.string.add_paycheck_title),
        onBack = requestBack,
        onSave = viewModel::openSaveDialog,
        saveEnabled = !uiState.isSaving,
        errorMessage = uiState.error?.takeIf { !uiState.showSaveDialog },
    ) {
        SmartImportBanner()
        BentoGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp)) {
                JournalWeekSelectorRow(
                    weekNumber = uiState.weekNumber,
                    weekLabel = weekLabel,
                    onPreviousWeek = viewModel::selectPreviousWeek,
                    onNextWeek = viewModel::selectNextWeek,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
                Text(
                    stringResource(R.string.add_paycheck_file_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = tc.TextSecondary,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                TlOutlinedButton(
                    onClick = { fileLauncher.launch(arrayOf("*/*")) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    enabled = !uiState.isParsingFile && !uiState.isSaving,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = AppIcons.AttachFile,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(stringResource(R.string.add_paycheck_add_file))
                    }
                }
                if (uiState.isParsingFile) {
                    Row(
                        modifier = Modifier.padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = tc.AccentPrimary,
                        )
                        Text(
                            stringResource(R.string.add_paycheck_parsing),
                            style = MaterialTheme.typography.bodyMedium,
                            color = tc.TextSecondary,
                        )
                    }
                }
                uiState.sourceFileName?.let { name ->
                    Text(
                        stringResource(R.string.add_paycheck_file_name, name),
                        style = MaterialTheme.typography.bodySmall,
                        color = tc.AccentPrimary,
                        modifier = Modifier
                            .padding(top = 6.dp)
                            .clickable { viewModel.openImportedFile(context) },
                    )
                }
                uiState.parseNotice?.let { notice ->
                    Text(
                        notice,
                        style = MaterialTheme.typography.bodySmall,
                        color = tc.AccentPrimary,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = uiState.amountText,
                    onValueChange = viewModel::setAmountText,
                    label = { Text(stringResource(R.string.paycheck_net_amount)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = UiDimens.InputMinHeight)
                        .focusRequester(amountFocus)
                        .blurGate(amountGate),
                    shape = RoundedCornerShape(14.dp),
                    isError = showAmountError != null,
                    supportingText = errorSupport(showAmountError),
                    keyboardOptions = formKeyboard(KeyboardType.Decimal, done = true),
                    keyboardActions = formKeyboardActions(
                        onDone = { if (amountError == null) viewModel.openSaveDialog() },
                    ),
                    colors = AppTextFieldDefaults.outlined(),
                )
                val parsedAmount = DecimalInput.parse(uiState.amountText)
                if (parsedAmount != null) {
                    Text(
                        text = MoneyFormat.formatCurrency(parsedAmount, decimals = 2),
                        style = AppTypography.HeroNumber,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                Text(
                    stringResource(R.string.paycheck_statement_details),
                    style = MaterialTheme.typography.titleSmall,
                    color = tc.TextPrimary,
                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                )
                PaycheckDetailInputs(
                    details = uiState.details,
                    error = uiState.detailError,
                    onChange = viewModel::updateDetails,
                )
                val last = uiState.lastAmount
                if (last != null && uiState.amountText.isBlank()) {
                    TextButton(
                        onClick = viewModel::applyLastAmount,
                        modifier = Modifier.padding(top = 4.dp),
                    ) {
                        Text(
                            stringResource(
                                R.string.ux_smart_default_last_amount,
                                MoneyFormat.formatCurrency(last, decimals = 2),
                            ),
                        )
                    }
                }
            }
        }
    }
}
