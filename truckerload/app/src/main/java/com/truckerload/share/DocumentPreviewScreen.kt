package com.truckerload.share

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.truckerload.R
import com.truckerload.domain.share.SmartFileConfidence
import com.truckerload.domain.share.SmartFileQuota
import com.truckerload.domain.share.SmartFileVerdict
import com.truckerload.presentation.theme.LocalTruckColors

@Composable
internal fun DocumentPreviewScreen(
    file: ShareKeptFile,
    verdict: SmartFileVerdict,
    pageCount: Int,
    remainingFree: Int?,
    onAutoFill: () -> Unit,
    onChangeCategory: () -> Unit,
    onSaveToOther: () -> Unit,
    onCancel: () -> Unit,
) {
    val tc = LocalTruckColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tc.Background)
            .padding(horizontal = 16.dp, vertical = 16.dp),
    ) {
        Text(
            text = stringResource(R.string.smart_preview_title),
            style = MaterialTheme.typography.headlineSmall,
            color = tc.TextPrimary,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = file.displayName,
            style = MaterialTheme.typography.titleMedium,
            color = tc.AccentPrimary,
            modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
        )
        if (verdict.duplicate != null) {
            Text(
                text = stringResource(R.string.smart_preview_duplicate),
                style = MaterialTheme.typography.bodyMedium,
                color = tc.Warning,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        DocumentPreviewBody(
            file = file,
            pageCount = pageCount,
            fault = verdict.previewFault,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(12.dp))
        PreviewActions(
            verdict = verdict,
            remainingFree = remainingFree,
            onAutoFill = onAutoFill,
            onChangeCategory = onChangeCategory,
            onSaveToOther = onSaveToOther,
            onCancel = onCancel,
        )
    }
}

@Composable
private fun PreviewActions(
    verdict: SmartFileVerdict,
    remainingFree: Int?,
    onAutoFill: () -> Unit,
    onChangeCategory: () -> Unit,
    onSaveToOther: () -> Unit,
    onCancel: () -> Unit,
) {
    if (verdict.showCategoryPill) {
        CategoryPill(verdict = verdict, onChangeCategory = onChangeCategory)
        Spacer(modifier = Modifier.height(8.dp))
    } else if (verdict.confidence == SmartFileConfidence.LOW) {
        Text(
            text = stringResource(R.string.smart_preview_low_confidence),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp),
        )
    }
    if (remainingFree != null) {
        Text(
            text = stringResource(
                R.string.smart_preview_quota,
                remainingFree,
                SmartFileQuota.FREE_PER_MONTH,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp),
        )
    }
    Button(
        onClick = onAutoFill,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
    ) {
        Text(text = stringResource(R.string.smart_preview_autofill), textAlign = TextAlign.Center)
    }
    if (verdict.previewFault != null) {
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
            onClick = onSaveToOther,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
        ) {
            Text(text = stringResource(R.string.smart_preview_save_other), textAlign = TextAlign.Center)
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
    OutlinedButton(
        onClick = onCancel,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
    ) {
        Text(text = stringResource(R.string.common_cancel), textAlign = TextAlign.Center)
    }
}

@Composable
private fun CategoryPill(verdict: SmartFileVerdict, onChangeCategory: () -> Unit) {
    val tc = LocalTruckColors.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(tc.CardBackground)
            .clickable(onClick = onChangeCategory)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(
                R.string.smart_preview_detected,
                stringResource(shareTypeLabelRes(verdict.shareType)),
            ),
            style = MaterialTheme.typography.labelLarge,
            color = tc.TextPrimary,
        )
        Text(
            text = stringResource(R.string.smart_preview_change),
            style = MaterialTheme.typography.labelLarge,
            color = tc.AccentPrimary,
        )
    }
}
