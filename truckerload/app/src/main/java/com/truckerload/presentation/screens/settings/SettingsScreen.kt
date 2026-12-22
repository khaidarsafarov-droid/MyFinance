package com.truckerload.presentation.screens.settings

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.truckerload.R
import com.truckerload.domain.notifications.QuietHours
import com.truckerload.domain.premium.PremiumFeature
import com.truckerload.domain.units.DisplayUnits
import com.truckerload.domain.units.MeasurementUnits
import com.truckerload.domain.week.WeekStartDay
import com.truckerload.presentation.components.verticalContentScroll
import com.truckerload.presentation.premium.PremiumPaywallOverlay
import com.truckerload.presentation.premium.rememberPremiumAccess
import com.truckerload.presentation.theme.LocalOledDarkEnabled
import com.truckerload.presentation.theme.LocalReduceMotion
import com.truckerload.presentation.theme.SoftUiColors
import com.truckerload.presentation.theme.screenEnterAnimation
import com.truckerload.presentation.utils.TabletCenteredContent
import com.truckerload.presentation.utils.useNavigationRail
import com.truckerload.sync.LoadAlarmTimeFormat
import com.truckerload.utils.AppLanguageManager
import kotlinx.coroutines.launch
import java.text.DateFormatSymbols

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    showBack: Boolean = false,
    onOpenPrivacy: () -> Unit = {},
    onOpenLanguage: () -> Unit = {},
    onOpenUnits: () -> Unit = {},
    motionSettled: Boolean = true,
    onOpenAbout: () -> Unit = {},
) {
    val settingsViewModel: SettingsViewModel = hiltViewModel()
    val settings by settingsViewModel.settingsSnapshot.collectAsStateWithLifecycle()
    val distanceUnit by DisplayUnits.current.collectAsStateWithLifecycle()
    val themeMode = settings.themeMode
    val oledDark = settings.oledDark
    val dynamicColor = settings.dynamicColor
    val reduceMotion = settings.reduceMotion
    val quietHoursEnabled = settings.quietHoursEnabled
    val quietHoursStart = settings.quietHoursStart
    val quietHoursEnd = settings.quietHoursEnd
    val notifyMissingWeek = settings.notifyMissingWeek
    val notifyMaintenance = settings.notifyMaintenance
    val loadWeekStartDay = settings.loadWeekStartDay
    val dieselWeekStartDay = settings.dieselWeekStartDay
    val thresholds by hiltViewModel<RpmThresholdsViewModel>().thresholds.collectAsStateWithLifecycle()
    val premium by rememberPremiumAccess().status.collectAsStateWithLifecycle()
    val locale = androidx.compose.ui.platform.LocalLocale.current.platformLocale
    val tablet = useNavigationRail()
    val motionReduced = LocalReduceMotion.current
    val brandPage = com.truckerload.presentation.theme.LocalBrandPalette.current.page
    val page = if (LocalOledDarkEnabled.current) SoftUiColors.BackgroundOled else brandPage

    var detail by remember { mutableStateOf(SettingsLaunch.takeInitialDetail()) }
    var paywallFor by remember { mutableStateOf<PremiumFeature?>(null) }
    val telegramChatId by settingsViewModel.telegramChatId.collectAsStateWithLifecycle()
    val telegramHasToken by settingsViewModel.telegramHasToken.collectAsStateWithLifecycle()
    val exportState by settingsViewModel.exportState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val messageScope = rememberCoroutineScope()
    val showMessage: (String) -> Unit = remember(snackbarHostState, messageScope) {
        { message -> messageScope.launch { snackbarHostState.showSnackbar(message, withDismissAction = true) } }
    }
    LaunchedEffect(detail) { settingsViewModel.refreshTelegramToken() }
    val telegramSubtitle = stringResource(
        TelegramRowStatus.subtitleRes(
            premiumUnlocked = premium.allows(PremiumFeature.TELEGRAM),
            hasToken = telegramHasToken,
            chatLinked = telegramChatId != null,
        ),
    )
    var cardsShown by remember { mutableStateOf(motionSettled) }
    LaunchedEffect(motionSettled) {
        if (motionSettled) cardsShown = true
    }

    val languageValue = if (AppLanguageManager.isFollowingSystem()) {
        stringResource(R.string.settings_language_system)
    } else {
        AppLanguageManager.getSupportedLanguages()
            .firstOrNull { it.code == AppLanguageManager.getCurrentLanguageCode() }
            ?.nativeName
            ?: stringResource(R.string.settings_language_en)
    }
    // One source of truth: the same unit the RPM row uses (4#17).
    val unitsValue = stringResource(
        if (distanceUnit.isMetric) R.string.settings_units_kilometers else R.string.settings_units_miles,
    )
    // Both days when loads and diesel start the week differently, like iOS ("Mon / Sun").
    val weekValue = remember(locale, loadWeekStartDay, dieselWeekStartDay) {
        val names = DateFormatSymbols(locale).shortWeekdays
        fun day(start: WeekStartDay): String = names.getOrNull(start.calendarDay)
            .orEmpty()
            .replace(".", "")
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
        if (loadWeekStartDay == dieselWeekStartDay) {
            day(loadWeekStartDay)
        } else {
            day(loadWeekStartDay) + " / " + day(dieselWeekStartDay)
        }
    }
    val context = LocalContext.current
    val is24Hour = DateFormat.is24HourFormat(context)
    val quietClock: (Int) -> String = { stored ->
        LoadAlarmTimeFormat.formatMinutes(QuietHours.normalize(stored), is24Hour, locale)
    }
    val quietValue = if (quietHoursEnabled) {
        stringResource(
            R.string.settings_quiet_range,
            quietClock(quietHoursStart),
            quietClock(quietHoursEnd),
        )
    } else {
        stringResource(R.string.settings_quiet_off)
    }
    val minRate = if (distanceUnit.isMetric) {
        MeasurementUnits.displayRatePerDistance(thresholds.minProfit)
    } else {
        thresholds.minProfit
    }
    val targetRate = if (distanceUnit.isMetric) {
        MeasurementUnits.displayRatePerDistance(thresholds.targetProfit)
    } else {
        thresholds.targetProfit
    }
    val rpmSubtitle = stringResource(
        R.string.settings_row_rpm_value,
        SettingsPremiumState.rpmAmount(minRate),
        SettingsPremiumState.rpmAmount(targetRate),
    )

    fun openPremium(feature: PremiumFeature, detailWhenUnlocked: SettingsDetail) {
        if (premium.allows(feature)) detail = detailWhenUnlocked else paywallFor = feature
    }

    CompositionLocalProvider(LocalSettingsMessage provides showMessage) {
        Scaffold(
            containerColor = page,
            contentWindowInsets = if (tablet) WindowInsets.safeDrawing else WindowInsets(0),
            snackbarHost = { SnackbarHost(snackbarHostState) },
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(page)
                    .padding(padding)
                    .verticalContentScroll(),
            ) {
                SettingsPremiumHeroHost(
                    showBack = showBack && !tablet,
                    onBack = onBack,
                )
                AnimatedVisibility(
                    visible = cardsShown,
                    enter = screenEnterAnimation(motionReduced),
                ) {
                    TabletCenteredContent {
                        SettingsBody(
                            csvMark = SettingsPremiumState.mark(true, premium.allows(PremiumFeature.EXPORT)),
                            csvSubtitle = stringResource(
                                if (exportState is SettingsViewModel.ExportState.Loading) {
                                    R.string.exporting_loads
                                } else {
                                    R.string.settings_row_csv_subtitle
                                },
                            ),
                            telegramMark = SettingsPremiumState.mark(true, premium.allows(PremiumFeature.TELEGRAM)),
                            telegramSubtitle = telegramSubtitle,
                            languageValue = languageValue,
                            unitsValue = unitsValue,
                            weekValue = weekValue,
                            rpmSubtitle = rpmSubtitle,
                            quietValue = quietValue,
                            themeMode = themeMode,
                            oledDark = oledDark,
                            dynamicColor = dynamicColor,
                            reduceMotion = reduceMotion,
                            notifyMissingWeek = notifyMissingWeek,
                            notifyMaintenance = notifyMaintenance,
                            settingsViewModel = settingsViewModel,
                            onBackup = { detail = SettingsDetail.DATA },
                            onCsv = {
                                val exporting = exportState is SettingsViewModel.ExportState.Loading
                                when {
                                    !premium.allows(PremiumFeature.EXPORT) -> paywallFor = PremiumFeature.EXPORT
                                    !exporting -> settingsViewModel.exportCsv()
                                }
                            },
                            pdfSubtitle = stringResource(
                                if (exportState is SettingsViewModel.ExportState.Loading) {
                                    R.string.exporting_loads
                                } else {
                                    R.string.settings_row_pdf_subtitle
                                },
                            ),
                            onPdf = {
                                val exporting = exportState is SettingsViewModel.ExportState.Loading
                                when {
                                    !premium.allows(PremiumFeature.EXPORT) -> paywallFor = PremiumFeature.EXPORT
                                    !exporting -> settingsViewModel.exportPdf()
                                }
                            },
                            onLanguage = onOpenLanguage,
                            onUnits = onOpenUnits,
                            onWeek = { detail = SettingsDetail.WEEK },
                            onRpm = { detail = SettingsDetail.RPM },
                            onTelegram = { openPremium(PremiumFeature.TELEGRAM, SettingsDetail.TELEGRAM) },
                            onQuiet = { detail = SettingsDetail.QUIET },
                            onPrivacy = onOpenPrivacy,
                            onAbout = onOpenAbout,
                        )
                    }
                }
                Spacer(Modifier.height(if (tablet) 24.dp else 16.dp))
            }
        }

        detail?.let { open ->
            SettingsDetailSheet(
                detail = open,
                loadsStart = loadWeekStartDay,
                dieselStart = dieselWeekStartDay,
                quietHoursEnabled = quietHoursEnabled,
                quietHoursStart = quietHoursStart,
                quietHoursEnd = quietHoursEnd,
                onOpenPrivacy = onOpenPrivacy,
                onDismiss = { detail = null },
            )
        }
        paywallFor?.let { feature ->
            PremiumPaywallOverlay(feature = feature, onDismiss = { paywallFor = null })
        }
        SettingsCsvExportResult(settingsViewModel = settingsViewModel)
    }
}
