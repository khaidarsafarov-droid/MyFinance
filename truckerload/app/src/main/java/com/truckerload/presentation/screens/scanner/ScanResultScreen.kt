package com.truckerload.presentation.screens.scanner

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.ingest.ReceiptKind
import com.truckerload.domain.ingest.ReceiptParsingEngine
import com.truckerload.domain.ingest.SavedAmount
import com.truckerload.domain.ingest.ScanDuplicateGuard
import com.truckerload.domain.ingest.ScanReview
import com.truckerload.domain.model.ScanDocumentCategory
import com.truckerload.presentation.components.DashboardHero
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.theme.BentoGlassTheme
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.utils.PhotoManager
import com.truckerload.utils.ocr.LanguageDetector
import com.truckerload.presentation.components.TlButton as Button
import com.truckerload.presentation.components.TlOutlinedButton as OutlinedButton

@Composable
@Suppress("LongMethod")
fun ScanResultScreen(
    pending: PendingScan,
    sessionCount: Int = 1,
    isAttachedToLoad: Boolean = false,
    onSaveToApp: () -> Unit,
    onSaveToPhone: () -> Unit,
    onShare: () -> Unit,
    onAddAnother: () -> Unit,
    onOpenGallery: () -> Unit,
    onCategoryChange: (ScanDocumentCategory) -> Unit = {},
    onBack: () -> Unit,
    onCreateEntry: ((ScanEntryHandoff.Target) -> Unit)? = null,
    onRetake: (() -> Unit)? = null,
    savedAmounts: Map<ReceiptKind, List<SavedAmount>> = emptyMap(),
) {
    val tc = LocalTruckColors.current
    val scroll = rememberScrollState()
    BackHandler { onBack() }
    var ocrExpanded by remember(pending.timestamp, pending.file.absolutePath) {
        mutableStateOf(false)
    }
    val hasOcr = pending.ocrText.isNotBlank()

    Scaffold(
        containerColor = BentoGlassTheme.ScreenBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            DashboardHero(
                title = stringResource(R.string.scan_results),
                showBack = true,
                onBack = onBack,
                actions = {
                    ScanResultOverflowMenu(
                        hasOcr = hasOcr,
                        ocrText = pending.ocrText,
                        onSaveToPhone = onSaveToPhone,
                        onOpenGallery = onOpenGallery,
                    )
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ScanPagePreview(
                path = pending.file.absolutePath,
                fallbackPageCount = pending.pageCount,
            )
            // Stage 3 polish: no raw file name, byte size or session counter; pages and time only.
            Text(
                text = stringResource(R.string.scan_pages, pending.pageCount) + " · " +
                    PhotoManager.formatDateTime(pending.timestamp),
                style = MaterialTheme.typography.bodyMedium,
                color = tc.TextSecondary,
            )

            Text(
                text = stringResource(R.string.scan_category_pick),
                style = MaterialTheme.typography.titleSmall,
                color = tc.TextPrimary,
            )
            ScanCategoryPickerChips(
                selected = pending.category,
                onSelect = onCategoryChange,
                enabled = !pending.savedToDb,
            )

            val review = remember(pending.ocrText, pending.category) {
                val kind = ScanReview.kindFor(pending.category)
                if (!hasOcr || kind == ReceiptKind.UNKNOWN) {
                    null
                } else {
                    ScanReview.of(ReceiptParsingEngine.read(pending.ocrText, kind))
                }
            }
            review?.let { ScanReviewCard(it) }
            val duplicate = remember(review, savedAmounts, pending.savedToDb) {
                review?.takeUnless { pending.savedToDb }?.let {
                    ScanDuplicateGuard.find(it.businessDate, it.amountCents, savedAmounts[it.kind].orEmpty())
                }
            }
            duplicate?.let { ScanDuplicateBanner(it) }

            Text(
                text = stringResource(R.string.ocr_text),
                style = MaterialTheme.typography.titleSmall,
                color = tc.TextPrimary,
            )
            if (!hasOcr) {
                Text(
                    text = stringResource(R.string.no_text_found),
                    style = MaterialTheme.typography.bodyMedium,
                    color = tc.TextSecondary,
                )
                if (onRetake != null && !pending.savedToDb) {
                    OutlinedButton(
                        onClick = onRetake,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("scan_retake"),
                    ) {
                        Text(stringResource(R.string.scan_retake))
                    }
                }
            } else {
                ScanOcrBlock(
                    pending = pending,
                    expanded = ocrExpanded,
                    onToggle = { ocrExpanded = !ocrExpanded },
                )
            }

            val entry = ScanEntryHandoff.target(pending.category).takeIf { onCreateEntry != null && !isAttachedToLoad }
            if (entry != null && onCreateEntry != null) {
                // One gold action: turn the scan into the record; saving the PDF alone is secondary.
                Button(
                    onClick = { onCreateEntry(entry) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("scan_create_entry"),
                ) {
                    val amount = review?.fields
                        ?.firstOrNull { it.key == "totalCents" || it.key == "netCents" }
                        ?.value?.toLongOrNull()?.let(ScanReviewFormat::money)
                    val label = stringResource(entry.labelRes)
                    Text(if (amount != null) "$label · $amount" else label)
                }
                OutlinedButton(
                    onClick = onSaveToApp,
                    enabled = !pending.savedToDb,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    val label = if (pending.savedToDb) R.string.scan_already_saved else R.string.scan_save_document_only
                    Text(stringResource(label))
                }
            } else {
                Button(
                    onClick = if (isAttachedToLoad) onShare else onSaveToApp,
                    enabled = isAttachedToLoad || !pending.savedToDb,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text(stringResource(primaryActionLabel(isAttachedToLoad, sessionCount, pending.savedToDb)))
                }
            }
            OutlinedButton(
                onClick = onAddAnother,
                enabled = !pending.savedToDb,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.scan_add_another))
            }
        }
    }
}

@Composable
private fun ScanOcrBlock(pending: PendingScan, expanded: Boolean, onToggle: () -> Unit) {
    val tc = LocalTruckColors.current
    val detectedLang = remember(pending.ocrText) { LanguageDetector.detect(pending.ocrText) }
    Text(
        text = ocrStatusLabel(detectedLang, pending.usedRussianEngine),
        style = MaterialTheme.typography.bodySmall,
        color = when (detectedLang) {
            "ru" -> tc.AccentProfit
            "en" -> tc.AccentPrimary
            else -> tc.TextSecondary
        },
    )
    TextButton(onClick = onToggle, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(if (expanded) R.string.ocr_hide_text else R.string.ocr_show_text),
                color = tc.AccentPrimary,
            )
            Icon(
                imageVector = if (expanded) AppIcons.ExpandLess else AppIcons.ExpandMore,
                contentDescription = null,
                tint = tc.AccentPrimary,
            )
        }
    }
    AnimatedVisibility(visible = expanded) {
        Text(
            text = pending.ocrText,
            style = MaterialTheme.typography.bodyMedium,
            color = tc.TextSecondary,
            modifier = Modifier.padding(bottom = 4.dp),
        )
    }
}

@Composable
private fun ocrStatusLabel(detectedLang: String, usedRussianEngine: Boolean): String = when (detectedLang) {
    "ru" -> stringResource(R.string.russian_text)

    "en" -> stringResource(R.string.english_text)

    else -> if (usedRussianEngine) {
        stringResource(R.string.ocr_russian_detected)
    } else {
        stringResource(R.string.ocr_mixed_text)
    }
}

private fun primaryActionLabel(attached: Boolean, sessionCount: Int, saved: Boolean): Int = when {
    attached && sessionCount > 1 -> R.string.scan_send_all_and_save
    attached -> R.string.scan_send_and_save
    saved -> R.string.scan_already_saved
    else -> R.string.common_save
}
