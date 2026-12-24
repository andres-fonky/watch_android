package com.ynk.software.fonkywatch.ui.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.ynk.software.fonkywatch.alarms.UpcomingAlarmNotifier

/** Whether the phone lets the app announce the alarms, and how to ask for it. */
internal class NotificationAccess(
    val isAllowed: Boolean,
    private val onRequest: () -> Unit,
    private val onOpenPhoneSettings: () -> Unit,
) {
    /** Android shows its question at most twice. Later requests do nothing. */
    fun request() {
        if (!isAllowed) onRequest()
    }

    fun openPhoneSettings() = onOpenPhoneSettings()
}

/** Checks again on every return to the app, because the user can change it in the phone. */
@Composable
internal fun rememberNotificationAccess(): NotificationAccess {
    val context = LocalContext.current
    var isAllowed by remember(context) { mutableStateOf(context.canNotify()) }
    LifecycleResumeEffect(context) {
        isAllowed = context.canNotify()
        onPauseOrDispose {}
    }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { isAllowed = context.canNotify() }

    return NotificationAccess(
        isAllowed = isAllowed,
        onRequest = {
            // Before Android 13 notifications are allowed unless the user turns them off.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        },
        onOpenPhoneSettings = { context.startActivity(notificationSettings(context)) },
    )
}

private fun Context.canNotify() = UpcomingAlarmNotifier(this).isAllowed()

private fun notificationSettings(context: Context): Intent =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    } else {
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        )
    }
