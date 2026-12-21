package com.truckerload.presentation.screens.about

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.truckerload.R
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.motion.DepthModalBottomSheet
import com.truckerload.presentation.theme.LocalBrandPalette
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.utils.BrandConstants

/** One tappable About row: icon, title, optional value (support address). */
@Suppress("MaxLineLength")
@Composable
internal fun AboutLinkRow(icon: ImageVector, title: String, onClick: () -> Unit, modifier: Modifier = Modifier, value: String? = null) {
    val tc = LocalTruckColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tc.AccentPrimary, modifier = Modifier.size(22.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 14.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = tc.TextPrimary,
            )
            if (!value.isNullOrBlank()) {
                Text(text = value, style = MaterialTheme.typography.bodySmall, color = tc.TextSecondary)
            }
        }
        Icon(AppIcons.ChevronRight, contentDescription = null, tint = tc.TextSecondary)
    }
}

/** Opens a web page in the browser. False when no app can open it. */
internal fun openAboutLink(context: Context, url: String): Boolean = startOrFalse(
    context,
    Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
)

/** Opens an empty email to the support address. False when the phone has no mail app. */
internal fun openSupportMail(context: Context, address: String): Boolean = startOrFalse(
    context,
    Intent(Intent.ACTION_SENDTO, "mailto:$address".toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
)

/** Store listing: the Play Store app first, then the web page. False when neither opens. */
internal fun openStoreListing(context: Context): Boolean {
    val id = context.packageName
    val market = Intent(Intent.ACTION_VIEW, "market://details?id=$id".toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val web = Intent(Intent.ACTION_VIEW, "https://play.google.com/store/apps/details?id=$id".toUri())
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return startOrFalse(context, market) || startOrFalse(context, web)
}

/** "TruckoRig 1.6.6 (27) • Android 15" for support chats; same shape as iOS. */
@Suppress("MaxLineLength")
internal fun aboutVersionInfo(versionName: String, versionCode: Int, androidRelease: String = Build.VERSION.RELEASE): String =
    "${BrandConstants.DISPLAY_NAME} $versionName ($versionCode) • Android $androidRelease"

internal fun copyVersionInfo(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(BrandConstants.DISPLAY_NAME, text))
}

/** Version line; a tap copies the version info (explicit user action, then a snackbar). */
@Composable
internal fun AboutVersionLine(text: String, onCopy: () -> Unit, modifier: Modifier = Modifier) {
    val hint = stringResource(R.string.about_version_copy_hint)
    Text(
        text = "$text · $hint",
        style = MaterialTheme.typography.bodySmall,
        color = LocalTruckColors.current.TextSecondary,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onCopy)
            .padding(vertical = 12.dp),
    )
}

@Composable
internal fun AboutSectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = LocalTruckColors.current.TextSecondary,
        modifier = modifier.semantics { heading() },
    )
}

private fun startOrFalse(context: Context, intent: Intent): Boolean = try {
    context.startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}

/** Open-source notices bundled as res/raw/open_source_licenses.txt (iOS: About → Licenses). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OpenSourceLicensesSheet(onDismiss: () -> Unit) {
    val resources = LocalResources.current
    val text = remember(resources) {
        runCatching {
            resources.openRawResource(R.raw.open_source_licenses).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull()
    }
    DepthModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = LocalBrandPalette.current.card,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
        ) {
            Text(
                text = stringResource(R.string.about_licenses),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = LocalTruckColors.current.TextPrimary,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            Text(
                text = text ?: stringResource(R.string.about_licenses_missing),
                style = MaterialTheme.typography.bodySmall,
                color = LocalTruckColors.current.TextSecondary,
            )
        }
    }
}
