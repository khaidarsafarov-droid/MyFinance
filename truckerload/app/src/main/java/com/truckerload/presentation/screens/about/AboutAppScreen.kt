package com.truckerload.presentation.screens.about

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.truckerload.BuildConfig
import com.truckerload.R
import com.truckerload.domain.feedback.ImprovementFeedbackMail
import com.truckerload.presentation.components.AppBrandLogo
import com.truckerload.presentation.components.SoftAppPageScaffold
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.presentation.premium.PRIVACY_URL
import com.truckerload.presentation.premium.TERMS_URL
import com.truckerload.presentation.theme.AppTextFieldDefaults
import com.truckerload.presentation.theme.BentoGlassCard
import com.truckerload.presentation.theme.BentoGlassTheme
import com.truckerload.presentation.theme.LocalTruckColors
import com.truckerload.presentation.utils.TabletCenteredContent
import kotlinx.coroutines.launch
import com.truckerload.presentation.components.TlTextButton as TextButton

/**
 * In-app how-to overview opened from the drawer «О приложении»: version, support address,
 * a searchable guide with collapsible sections, Privacy Policy, Terms of Use and licenses.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Suppress("LongMethod")
fun AboutAppScreen(onBack: () -> Unit, onWriteImprove: () -> Unit = {}, onOpenRoute: (String) -> Unit = {}) {
    val tc = LocalTruckColors.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val locale = LocalLocale.current.platformLocale
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    var opened by rememberSaveable { mutableStateOf(emptyList<Int>()) }
    var licensesOpen by rememberSaveable { mutableStateOf(false) }
    var whatsNewOpen by rememberSaveable { mutableStateOf(false) }
    val texts = AboutGuideSections.map { stringResource(it.title) to stringResource(it.body) }
    val visible = remember(texts, query, locale) { AboutGuideSearch.visibleIndexes(texts, query, locale) }
    val showMessage: (String) -> Unit = { message -> scope.launch { snackbarHostState.showSnackbar(message) } }
    val linkFailed = stringResource(R.string.about_link_failed)
    val versionCopied = stringResource(R.string.about_version_copied)
    val versionLine = stringResource(R.string.about_app_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)

    SoftAppPageScaffold(
        title = stringResource(R.string.about_app_title),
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
                .verticalScroll(rememberScrollState()),
        ) {
            TabletCenteredContent {
                Column(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    AppBrandLogo(size = 88.dp)
                    Text(
                        text = stringResource(R.string.home_brand_title),
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = tc.AccentPrimary,
                    )
                    AboutVersionLine(
                        text = versionLine,
                        onCopy = {
                            val info = aboutVersionInfo(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)
                            copyVersionInfo(context, info)
                            showMessage(versionCopied)
                        },
                    )
                    Text(
                        text = stringResource(R.string.about_app_intro),
                        style = MaterialTheme.typography.bodyLarge,
                        color = tc.TextPrimary,
                    )
                    AboutSectionLabel(stringResource(R.string.about_quick_actions))
                    BentoGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column {
                            AboutLinkRow(
                                icon = AppIcons.Info,
                                title = stringResource(R.string.about_whats_new_title),
                                onClick = { whatsNewOpen = true },
                            )
                            AboutLinkRow(
                                icon = AppIcons.Edit,
                                title = stringResource(R.string.improve_title),
                                onClick = onWriteImprove,
                            )
                            AboutLinkRow(
                                icon = AppIcons.Email,
                                title = stringResource(R.string.about_support),
                                value = ImprovementFeedbackMail.SUPPORT_EMAIL,
                                onClick = {
                                    if (!openSupportMail(context, ImprovementFeedbackMail.SUPPORT_EMAIL)) {
                                        val mail = ImprovementFeedbackMail.SUPPORT_EMAIL
                                        showMessage(resources.getString(R.string.about_no_mail_app, mail))
                                    }
                                },
                            )
                            AboutLinkRow(
                                icon = AppIcons.Star,
                                title = stringResource(R.string.about_rate_app),
                                onClick = { if (!openStoreListing(context)) showMessage(linkFailed) },
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.about_guide_heading),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = tc.TextPrimary,
                        modifier = Modifier.semantics { heading() },
                    )
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.about_guide_search_hint)) },
                        leadingIcon = { Icon(AppIcons.Search, contentDescription = null) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(
                                        AppIcons.Close,
                                        contentDescription = stringResource(R.string.about_guide_search_clear),
                                    )
                                }
                            }
                        },
                        colors = AppTextFieldDefaults.outlined(),
                    )
                    if (visible.isEmpty()) {
                        Text(
                            text = stringResource(R.string.about_guide_no_results),
                            style = MaterialTheme.typography.bodyMedium,
                            color = tc.TextSecondary,
                        )
                    }
                    AboutGuideSearch.grouped(visible).forEach { (category, indexes) ->
                        AboutSectionLabel(stringResource(category.titleRes))
                        indexes.forEach { index ->
                            val (title, body) = texts[index]
                            val route = AboutGuideSections[index].route
                            GuideSection(
                                title = title,
                                body = body,
                                expanded = AboutGuideSearch.isExpanded(index, query, opened.toSet()),
                                onToggle = {
                                    opened = if (index in opened) opened - index else opened + index
                                },
                                onOpen = route?.let { target -> { onOpenRoute(target) } },
                            )
                        }
                    }

                    BentoGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column {
                            AboutLinkRow(
                                icon = AppIcons.PrivacyTip,
                                title = stringResource(R.string.about_privacy_policy),
                                onClick = { if (!openAboutLink(context, PRIVACY_URL)) showMessage(linkFailed) },
                            )
                            AboutLinkRow(
                                icon = AppIcons.Description,
                                title = stringResource(R.string.about_terms_of_use),
                                onClick = { if (!openAboutLink(context, TERMS_URL)) showMessage(linkFailed) },
                            )
                            AboutLinkRow(
                                icon = AppIcons.Info,
                                title = stringResource(R.string.about_licenses),
                                onClick = { licensesOpen = true },
                            )
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
    if (whatsNewOpen) {
        AboutWhatsNewSheet(onDismiss = { whatsNewOpen = false })
    }
    if (licensesOpen) {
        OpenSourceLicensesSheet(onDismiss = { licensesOpen = false })
    }
}

private val LEADING_NUMBER = Regex("^\\d+\\.\\s*")

@Suppress("MaxLineLength")
@Composable
private fun GuideSection(title: String, body: String, expanded: Boolean, onToggle: () -> Unit, onOpen: (() -> Unit)? = null) {
    val tc = LocalTruckColors.current
    val state = stringResource(if (expanded) R.string.about_guide_expanded else R.string.about_guide_collapsed)
    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(color = BentoGlassTheme.CardBorderMuted)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clickable(role = Role.Button, onClick = onToggle)
                .semantics(mergeDescendants = true) {
                    heading()
                    stateDescription = state
                }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = tc.TextPrimary,
                modifier = Modifier.weight(1f),
            )
            Icon(
                if (expanded) AppIcons.ExpandLess else AppIcons.ExpandMore,
                contentDescription = null,
                tint = tc.TextSecondary,
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(bottom = 8.dp)) {
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = tc.TextSecondary,
                )
                if (onOpen != null) {
                    TextButton(onClick = onOpen) {
                        Text(stringResource(R.string.about_guide_open, title.replaceFirst(LEADING_NUMBER, "")))
                    }
                }
            }
        }
    }
}
