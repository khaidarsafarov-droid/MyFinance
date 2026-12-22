package com.truckerload.presentation.screens.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.truckerload.BuildConfig
import com.truckerload.R
import com.truckerload.data.preferences.AppThemeMode
import com.truckerload.presentation.icons.AppIcons

@Composable
@Suppress("LongMethod")
internal fun SettingsBody(
    csvMark: SettingsPremiumMark,
    csvSubtitle: String,
    telegramMark: SettingsPremiumMark,
    telegramSubtitle: String,
    languageValue: String,
    unitsValue: String,
    weekValue: String,
    rpmSubtitle: String,
    quietValue: String,
    themeMode: AppThemeMode,
    oledDark: Boolean,
    dynamicColor: Boolean,
    reduceMotion: Boolean,
    notifyMissingWeek: Boolean,
    notifyMaintenance: Boolean,
    settingsViewModel: SettingsViewModel,
    onBackup: () -> Unit,
    onCsv: () -> Unit,
    onLanguage: () -> Unit,
    onUnits: () -> Unit,
    onWeek: () -> Unit,
    onRpm: () -> Unit,
    onTelegram: () -> Unit,
    onQuiet: () -> Unit,
    onPrivacy: () -> Unit,
    modifier: Modifier = Modifier,
    onAbout: () -> Unit = {},
    pdfSubtitle: String = "",
    onPdf: () -> Unit = {},
) {
    Column(modifier = modifier.fillMaxWidth()) {
        SettingsSectionHeader(stringResource(R.string.settings_section_data))
        SettingsCard {
            SettingsNavRow(
                icon = AppIcons.Backup,
                title = stringResource(R.string.settings_row_backup),
                subtitle = stringResource(R.string.settings_row_backup_subtitle),
                onClick = onBackup,
            )
            SettingsNavRow(
                icon = AppIcons.TableChart,
                title = stringResource(R.string.export_csv),
                subtitle = csvSubtitle,
                mark = csvMark,
                onClick = onCsv,
            )
            SettingsNavRow(
                icon = AppIcons.Share,
                title = stringResource(R.string.export_pdf),
                subtitle = pdfSubtitle.ifBlank { stringResource(R.string.settings_row_pdf_subtitle) },
                mark = csvMark,
                onClick = onPdf,
            )
            AutoBackupSettingsRow()
        }

        SettingsSectionHeader(stringResource(R.string.settings_section_appearance))
        SettingsCard {
            ThemeSettingsSection(
                selected = themeMode,
                oledDark = oledDark,
                dynamicColor = dynamicColor,
            )
            WidgetSettingsRow()
            AccessibilitySettingsSection(reduceMotion = reduceMotion)
            FeedbackSettingsSection(settingsViewModel = settingsViewModel)
        }

        SettingsSectionHeader(stringResource(R.string.settings_section_language))
        SettingsCard {
            SettingsNavRow(
                icon = AppIcons.Flag,
                title = stringResource(R.string.settings_language_title),
                subtitle = stringResource(R.string.settings_language_desc),
                value = languageValue,
                onClick = onLanguage,
            )
            SettingsNavRow(
                icon = AppIcons.Route,
                title = stringResource(R.string.settings_units_title),
                subtitle = stringResource(R.string.settings_units_desc),
                value = unitsValue,
                onClick = onUnits,
            )
            SettingsNavRow(
                icon = AppIcons.CalendarMonth,
                title = stringResource(R.string.settings_week_start_title),
                subtitle = stringResource(R.string.settings_row_week_subtitle),
                value = weekValue,
                onClick = onWeek,
            )
        }

        SettingsSectionHeader(stringResource(R.string.settings_section_loads))
        SettingsCard {
            SettingsNavRow(
                icon = AppIcons.Gauge,
                title = stringResource(R.string.settings_rpm_thresholds_title),
                subtitle = rpmSubtitle,
                onClick = onRpm,
            )
            SettingsNavRow(
                icon = AppIcons.Send,
                title = stringResource(R.string.settings_row_telegram),
                subtitle = telegramSubtitle,
                mark = telegramMark,
                onClick = onTelegram,
            )
        }

        SettingsSectionHeader(stringResource(R.string.settings_section_notifications))
        SettingsCard {
            NotificationSettingsSection(
                notifyMissingWeek = notifyMissingWeek,
                notifyMaintenance = notifyMaintenance,
            )
            SettingsNavRow(
                icon = AppIcons.Schedule,
                title = stringResource(R.string.settings_quiet_hours_title),
                subtitle = stringResource(R.string.settings_quiet_hours_desc),
                value = quietValue,
                onClick = onQuiet,
            )
        }

        SettingsSectionHeader(stringResource(R.string.settings_section_security))
        SettingsCard {
            BiometricSettingsSection()
            SettingsNavRow(
                icon = AppIcons.PrivacyTip,
                title = stringResource(R.string.settings_row_privacy),
                subtitle = stringResource(R.string.settings_row_privacy_subtitle),
                onClick = onPrivacy,
            )
        }

        SettingsSectionHeader(stringResource(R.string.settings_section_about))
        SettingsCard {
            // GB-137 area 4 #15: same About set as iOS (feedback, guide, privacy policy and terms live there).
            SettingsNavRow(
                icon = AppIcons.Info,
                title = stringResource(R.string.settings_row_about),
                subtitle = stringResource(R.string.settings_row_about_subtitle),
                onClick = onAbout,
            )
            SettingsShareAppSection()
            SettingsInfoRow(
                icon = AppIcons.Info,
                title = stringResource(R.string.settings_row_version),
                subtitle = stringResource(R.string.settings_version_subtitle),
                value = BuildConfig.VERSION_NAME,
            )
        }
        Spacer(Modifier.height(12.dp))
        DeleteAccountSection()
    }
}
