@file:Suppress("ktlint")

package com.truckerload.presentation.screens.feedback

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.truckerload.BuildConfig
import com.truckerload.R
import com.truckerload.domain.feedback.ImprovementFeedbackMail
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

/** FORM: writing. MAIL_OPENED: back from the mail app; we cannot know whether Send was tapped. */
internal enum class FeedbackStage {
    FORM,
    MAIL_OPENED,
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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
    var message by rememberSaveable { mutableStateOf("") }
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
                            onDone = onBack,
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
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                ImprovementFeedbackMail.Topic.entries.forEach { option ->
                                    FeedbackTopicChip(
                                        label = stringResource(topicLabelRes(option)),
                                        selected = topic == option,
                                        onClick = { topic = option },
                                    )
                                }
                            }
                            if (topic == ImprovementFeedbackMail.Topic.WORKS) {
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
                                    if (it.isNotBlank()) emptyError = false
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 180.dp),
                                minLines = 6,
                                label = { Text(stringResource(R.string.improve_message_label)) },
                                placeholder = { Text(stringResource(R.string.improve_message_hint)) },
                                isError = emptyError,
                                supportingText = if (emptyError) {
                                    { Text(stringResource(R.string.improve_empty)) }
                                } else {
                                    null
                                },
                                colors = AppTextFieldDefaults.outlined(),
                            )
                            FeedbackDiagnosticsToggle(
                                checked = includeDiagnostics,
                                onCheckedChange = { includeDiagnostics = it },
                            )
                            Button(
                                onClick = {
                                    val device = ImprovementFeedbackMail.deviceModel(Build.MANUFACTURER, Build.MODEL)
                                    val draft = ImprovementFeedbackMail.compose(
                                        topic = topic,
                                        message = message,
                                        topicLabel = resources.getString(topicLabelRes(topic)),
                                        appVersion = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                                        androidRelease = "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                                        topicLine = resources.getString(R.string.improve_mail_topic),
                                        deviceModel = device,
                                        includeDiagnostics = includeDiagnostics,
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
private fun NoMailAppDialog(onCopy: () -> Unit, onShare: () -> Unit, onDismiss: () -> Unit) {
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

private fun topicLabelRes(topic: ImprovementFeedbackMail.Topic): Int = when (topic) {
    ImprovementFeedbackMail.Topic.ADD -> R.string.improve_topic_add
    ImprovementFeedbackMail.Topic.IMPROVE -> R.string.improve_topic_improve
    ImprovementFeedbackMail.Topic.WORKS -> R.string.improve_topic_works
    ImprovementFeedbackMail.Topic.BROKEN -> R.string.improve_topic_broken
}
