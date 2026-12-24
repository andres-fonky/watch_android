package com.ynk.software.fonkywatch.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log

/** The phone's screen where the user allows the notifications of the app. */
internal fun notificationSettings(context: Context): Intent =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    } else {
        appDetailsSettings(context)
    }

internal fun Context.packageUri(): Uri = Uri.fromParts("package", packageName, null)

/** Opens [screen], or the phone's page about the app if the phone does not have that screen. */
internal fun Context.openPhoneSettings(screen: Intent) {
    listOf(screen, appDetailsSettings(this)).forEach { intent ->
        try {
            startActivity(intent)
            return
        } catch (e: ActivityNotFoundException) {
            Log.w("PhoneSettings", "This phone has no screen for ${intent.action}", e)
        }
    }
}

private fun appDetailsSettings(context: Context) =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, context.packageUri())
