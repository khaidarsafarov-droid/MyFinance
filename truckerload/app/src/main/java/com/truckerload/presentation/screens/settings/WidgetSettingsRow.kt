package com.truckerload.presentation.screens.settings

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.truckerload.R
import com.truckerload.presentation.icons.AppIcons
import com.truckerload.widget.glance.OneUiWideGlanceReceiver

/**
 * Settings → Appearance: puts the TruckoRig widget on the home screen (iOS has a Widget
 * settings entry here). Launchers that cannot pin a widget get short manual steps instead.
 */
@Composable
internal fun WidgetSettingsRow(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val showMessage = LocalSettingsMessage.current
    val manual = stringResource(R.string.settings_widget_manual)
    SettingsNavRow(
        icon = AppIcons.Widgets,
        title = stringResource(R.string.settings_widget_title),
        subtitle = stringResource(R.string.settings_widget_subtitle),
        onClick = { if (!requestWidgetPin(context)) showMessage(manual) },
        modifier = modifier,
    )
}

/** Asks the launcher to pin the wide widget. False when the launcher cannot do it. */
internal fun requestWidgetPin(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
    val manager = context.getSystemService(AppWidgetManager::class.java) ?: return false
    if (!manager.isRequestPinAppWidgetSupported) return false
    val provider = ComponentName(context, OneUiWideGlanceReceiver::class.java)
    return runCatching { manager.requestPinAppWidget(provider, null, null) }.getOrDefault(false)
}
