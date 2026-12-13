@file:Suppress("ktlint")

package com.truckerload.presentation.screens.feedback

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.truckerload.BuildConfig
import com.truckerload.R
import com.truckerload.domain.feedback.ImprovementFeedbackMail
import com.truckerload.domain.premium.PremiumFeature
import com.truckerload.presentation.premium.rememberPremiumAccess
import com.truckerload.presentation.components.SoftAppPageScaffold
import com.truckerload.presentation.components.TlButton as Button
import com.truckerload.presentation.components.TlOutlinedButton as OutlinedButton
import com.truckerload.presentation.components.TlTextButton as TextButton
import com.truckerload.presentation.components.verticalContentScroll
import com.truckerload.presentation.screens.about.openStoreListing
import com.truckerload.presentation.theme.AppTextFieldDefaults
import com.truckerload.presentation.theme.BentoGlassCard
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.utils.TabletCenteredContent
import com.truckerload.utils.ImprovementFeedbackSendResult
import com.truckerload.utils.ImprovementFeedbackSender
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Suppress("LongMethod")
fun ImprovementFeedbackScreen(
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val tc = LocalTruckColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var topic by rememberSaveable { mutableStateOf(ImprovementFeedbackMail.Topic.IMPROVE) }
    var message by rememberSaveable { mutableStateOf(FeedbackDraftStore.load(context)) }
    val premium by rememberPremiumAccess().status.collectAsStateWithLifecycle()
    val plan = if (premium.allows(PremiumFeature.EXPORT)) "Premium" else "Free"
    val localeTag = LocalConfiguration.current.locales[0].toString()
    val appVersion = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
    val androidRelease = "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
    val device = ImprovementFeedbackMail.deviceModel(Build.MANUFACTURER, Build.MODEL)
    var emptyError by rememberSaveable { mutableStateOf(false) }
    var stage by rememberSaveable { mutableStateOf(FeedbackStage.FORM) }
    var awaitingReturn by rememberSaveable { mutableStateOf(false) }
    var leftForMail by rememberSaveable { mutableStateOf(false) }
    var noMailDraft by remember { mutableStateOf<ImprovementFeedbackMail.Draft?>(null) }
    var includeDiagnostics by rememberSaveable { mutableStateOf(true) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, awaitingReturn, leftForMail) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE && awaitingReturn) {
                leftForMail = true
            }
            if (event == Lifecycle.Event.ON_RESUME && awaitingReturn && leftForMail) {
                stage = FeedbackStage.MAIL_OPENED
                awaitingReturn = false
                leftForMail = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    SoftAppPageScaffold(
        title = stringResource(R.string.improve_title),
        useDashboardHero = true,
        showBack = true,
        onBack = onBack,
        showPhoneMenu = false,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalContentScroll(),
        ) {
            TabletCenteredContent {
                Column(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (stage == FeedbackStage.MAIL_OPENED) {
                        FeedbackMailOpened(
                            onDone = {
                                FeedbackDraftStore.clear(context)
                                message = ""
                                onBack()
                            },
                            onEdit = { stage = FeedbackStage.FORM },
                        )
                        return@Column
                    }

                    Text(
                        text = stringResource(R.string.improve_intro),
                        style = MaterialTheme.typography.bodyLarge,
                        color = tc.TextPrimary,
                    )
                    Text(
                        text = stringResource(R.string.improve_to, ImprovementFeedbackMail.SUPPORT_EMAIL),
                        style = MaterialTheme.typography.bodySmall,
                        color = tc.TextSecondary,
                    )
                    BentoGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.improve_topic),
                                style = MaterialTheme.typography.titleSmall,
                                color = tc.TextPrimary,
                            )
                            FeedbackTopicGrid(selected = topic, onSelect = { topic = it })
                            if (topic.offersStoreRating) {
                                FeedbackRateCard(
                                    onRate = {
                                        if (!openStoreListing(context)) {
                                            val failed = resources.getString(R.string.about_link_failed)
                                            scope.launch { snackbarHostState.showSnackbar(failed) }
                                        }
                                    },
                                )
                            }
                            OutlinedTextField(
                                value = message,
                                onValueChange = {
                                    message = it
                                    FeedbackDraftStore.save(context, it)
                                    if (it.isNotBlank()) emptyError = false
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 180.dp),
                                minLines = 6,
                                label = { Text(stringResource(R.string.improve_message_label)) },
                                placeholder = { Text(stringResource(R.string.improve_message_hint)) },
                                isError = emptyError,
                                supportingText = {
                                    Row(modifier = Modifier.fillMaxWidth()) {
                                        if (emptyError) {
                                            Text(stringResource(R.string.improve_empty), modifier = Modifier.weight(1f))
                                        } else {
                                            Spacer(Modifier.weight(1f))
                                        }
                                        Text(stringResource(R.string.improve_counter, message.length))
                                    }
                                },
                                colors = AppTextFieldDefaults.outlined(),
                            )
                            FeedbackDiagnosticsToggle(
                                checked = includeDiagnostics,
                                preview = ImprovementFeedbackMail.diagnosticsLine(
                                    appVersion, androidRelease, device, plan, localeTag,
                                ),
                                onCheckedChange = { includeDiagnostics = it },
                            )
                            Button(
                                onClick = {
                                    val draft = ImprovementFeedbackMail.compose(
                                        topic = topic,
                                        message = message,
                                        topicLabel = resources.getString(feedbackTopicLabelRes(topic)),
                                        appVersion = appVersion,
                                        androidRelease = androidRelease,
                                        topicLine = resources.getString(R.string.improve_mail_topic),
                                        deviceModel = device,
                                        includeDiagnostics = includeDiagnostics,
                                        plan = plan,
                                        locale = localeTag,
                                    )
                                    if (draft == null) {
                                        emptyError = true
                                        return@Button
                                    }
                                    when (ImprovementFeedbackSender.send(context, draft)) {
                                        ImprovementFeedbackSendResult.OPENED_EMAIL -> {
                                            awaitingReturn = true
                                            leftForMail = false
                                        }
                                        ImprovementFeedbackSendResult.NO_EMAIL_APP -> noMailDraft = draft
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.improve_send))
                            }
                        }
                    }
                }
            }
        }
    }

    noMailDraft?.let { draft ->
        NoMailAppDialog(
            onCopy = {
                ImprovementFeedbackSender.copyDraft(context, draft)
                noMailDraft = null
                scope.launch {
                    snackbarHostState.showSnackbar(
                        resources.getString(R.string.improve_copied, ImprovementFeedbackMail.SUPPORT_EMAIL),
                        withDismissAction = true,
                    )
                }
            },
            onCopyAddress = {
                ImprovementFeedbackSender.copyAddress(context)
                noMailDraft = null
                scope.launch {
                    snackbarHostState.showSnackbar(
                        resources.getString(R.string.improve_copied_address, ImprovementFeedbackMail.SUPPORT_EMAIL),
                        withDismissAction = true,
                    )
                }
            },
            onShare = {
                noMailDraft = null
                if (!ImprovementFeedbackSender.shareDraft(context, draft)) {
                    scope.launch {
                        snackbarHostState.showSnackbar(resources.getString(R.string.improve_share_failed))
                    }
                }
            },
            onDismiss = { noMailDraft = null },
        )
    }
}

@Composable
private fun NoMailAppDialog(onCopy: () -> Unit, onCopyAddress: () -> Unit, onShare: () -> Unit, onDismiss: () -> Unit) {
    val tc = LocalTruckColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.improve_no_mail_title), color = tc.TextPrimary) },
        text = {
            Text(
                stringResource(R.string.improve_no_mail_body, ImprovementFeedbackMail.SUPPORT_EMAIL),
                color = tc.TextSecondary,
            )
        },
        confirmButton = {
            Button(onClick = onCopy) { Text(stringResource(R.string.improve_copy_text)) }
        },
        dismissButton = {
            Column(horizontalAlignment = Alignment.End) {
                OutlinedButton(onClick = onCopyAddress) { Text(stringResource(R.string.improve_copy_address)) }
                OutlinedButton(onClick = onShare) { Text(stringResource(R.string.improve_share_text)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
            }
        },
    )
}

/** Honest result: the mail app was opened. We do not claim the email was sent. */
@Composable
private fun FeedbackMailOpened(onDone: () -> Unit, onEdit: () -> Unit) {
    val tc = LocalTruckColors.current
    BentoGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.improve_mail_opened_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = tc.AccentPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.improve_mail_opened_body),
                style = MaterialTheme.typography.bodyLarge,
                color = tc.TextPrimary,
                textAlign = TextAlign.Center,
            )
            Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.improve_done))
            }
            OutlinedButton(onClick = onEdit, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.improve_edit_again))
            }
        }
    }
}
