@file:Suppress("ktlint")

package com.truckerload.presentation.screens.privacy

import com.truckerload.presentation.icons.AppIcons

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.truckerload.R
import com.truckerload.presentation.premium.PRIVACY_URL
import com.truckerload.presentation.components.SoftAppPageScaffold
import com.truckerload.presentation.components.verticalContentScroll
import com.truckerload.presentation.screens.settings.PrivacySettingsSection
import com.truckerload.presentation.utils.adaptiveHorizontalPadding
import com.truckerload.presentation.utils.useNavigationRail

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacySettingsScreen(
    onBack: () -> Unit,
    showBack: Boolean = true,
) {
    val tabletChrome = useNavigationRail()
    val context = LocalContext.current

    SoftAppPageScaffold(
        title = stringResource(R.string.privacy_screen_title),
        useDashboardHero = true,
        showBack = showBack && !tabletChrome,
        onBack = onBack,
        showPhoneMenu = false,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(padding)
                .verticalContentScroll()
                .padding(horizontal = adaptiveHorizontalPadding(), vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Permission statuses live here now, so Settings opens this screen in one tap (4#18).
            PrivacySettingsSection(showOpenRow = false)
            PrivacyTrustCard(
                icon = AppIcons.Lock,
                title = stringResource(R.string.privacy_card_loads_title),
                body = stringResource(R.string.privacy_card_loads_body_device),
            )
            PrivacyTrustCard(
                icon = AppIcons.Send,
                title = stringResource(R.string.privacy_card_bot_title),
                body = stringResource(R.string.privacy_card_bot_body),
            )
            PrivacyTrustCard(
                icon = AppIcons.CloudUpload,
                title = stringResource(R.string.privacy_card_backup_title),
                body = stringResource(R.string.privacy_card_backup_body),
            )
            PrivacyTrustCard(
                icon = AppIcons.Star,
                title = stringResource(R.string.privacy_card_play_title),
                body = stringResource(R.string.privacy_card_play_body),
            )
            TextButton(
                onClick = {
                    val intent = Intent(Intent.ACTION_VIEW, PRIVACY_URL.toUri()).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    runCatching { context.startActivity(intent) }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.paywall_privacy_link))
            }
        }
    }
}
