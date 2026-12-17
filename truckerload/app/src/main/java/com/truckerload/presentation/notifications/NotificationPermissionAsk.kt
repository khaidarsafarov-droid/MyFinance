package com.truckerload.presentation.notifications

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.truckerload.R
import com.truckerload.presentation.privacy.PermissionRationaleDialog
import com.truckerload.presentation.utils.openAppNotificationSettings

/**
 * Asks for notifications only when the driver turns on something that rings (7#7): a pickup
 * alarm or a reminder switch. No prompt on every launch. After one "Don't allow" the system
 * dialog stops appearing, so Continue opens the app's notification settings instead.
 */
@Composable
fun rememberNotificationPermissionAsk(): () -> Unit {
    val context = LocalContext.current
    var show by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) NotificationPermissionAsk.markDenied(context)
    }
    if (show) {
        PermissionRationaleDialog(
            title = stringResource(R.string.notification_permission_rationale_title),
            body = stringResource(R.string.notification_permission_rationale),
            onContinue = {
                show = false
                if (NotificationPermissionAsk.canRequest(context)) {
                    launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    openAppNotificationSettings(context)
                }
            },
            onDismiss = { show = false },
        )
    }
    return { if (NotificationPermissionAsk.needed(context)) show = true }
}

internal object NotificationPermissionAsk {
    private const val PREFS = "notification_permission"
    private const val KEY_DENIED = "denied"

    fun needed(context: Context): Boolean = !NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** True while the system permission dialog can still appear (Android 13+ only). */
    @ChecksSdkIntAtLeast(api = Build.VERSION_CODES.TIRAMISU)
    fun canRequest(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        return !granted && !prefs(context).getBoolean(KEY_DENIED, false)
    }

    fun markDenied(context: Context) {
        prefs(context).edit { putBoolean(KEY_DENIED, true) }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
