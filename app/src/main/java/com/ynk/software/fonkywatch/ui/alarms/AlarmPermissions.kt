package com.ynk.software.fonkywatch.ui.alarms

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration.UI_MODE_NIGHT_YES
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.annotation.VisibleForTesting
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.alarms.RingingNotifier
import com.ynk.software.fonkywatch.data.DataStoreSettingsRepository
import com.ynk.software.fonkywatch.data.SettingsRepository
import com.ynk.software.fonkywatch.data.settingsDataStore
import com.ynk.software.fonkywatch.ui.notificationSettings
import com.ynk.software.fonkywatch.ui.openPhoneSettings
import com.ynk.software.fonkywatch.ui.packageUri
import com.ynk.software.fonkywatch.ui.theme.FonkyWatchTheme
import java.io.IOException
import kotlinx.coroutines.launch

/** What the phone does not allow, the most serious first. */
enum class AlarmProblem(@param:StringRes val message: Int) {
    EXACT_ALARMS(R.string.alarm_problem_exact),
    NOTIFICATIONS(R.string.alarm_problem_notifications),
    FULL_SCREEN(R.string.alarm_problem_full_screen),
}

/**
 * What the alarms need from the phone.
 *
 * @property problem the most serious problem, or null if there is none.
 * @property isExplaining whether to explain the notifications, before the phone asks for them.
 */
class AlarmPermissions(
    val problem: AlarmProblem? = null,
    val isExplaining: Boolean = false,
    val onAlarmAdded: () -> Unit = {},
    val onExplanationAccept: () -> Unit = {},
    val onExplanationCancel: () -> Unit = {},
    val onProblemClick: () -> Unit = {},
)

/** @param hasAsked whether the app has already asked for the notifications by itself. */
@Composable
internal fun rememberAlarmPermissions(
    hasAsked: Boolean,
    viewModel: AlarmPermissionsViewModel = viewModel(factory = AlarmPermissionsViewModel.Factory),
): AlarmPermissions {
    val context = LocalContext.current
    var problem by remember(context) { mutableStateOf(context.findAlarmProblem()) }
    var isExplaining by rememberSaveable { mutableStateOf(false) }
    // On every return to the app, because the user can change it in the phone.
    LifecycleResumeEffect(context) {
        problem = context.findAlarmProblem()
        onPauseOrDispose {}
    }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { problem = context.findAlarmProblem() }

    return AlarmPermissions(
        problem = problem,
        isExplaining = isExplaining,
        onAlarmAdded = { if (!hasAsked && context.needsToAskNotifications()) isExplaining = true },
        onExplanationAccept = {
            isExplaining = false
            viewModel.onNotificationsAsked()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        },
        onExplanationCancel = {
            isExplaining = false
            viewModel.onNotificationsAsked()
        },
        onProblemClick = { problem?.let { context.openPhoneSettings(it.settings(context)) } },
    )
}

class AlarmPermissionsViewModel(private val repository: SettingsRepository) : ViewModel() {

    /** Remembers that the app has asked, so that it does not ask by itself again. */
    fun onNotificationsAsked() {
        viewModelScope.launch {
            try {
                repository.updateSettings { copy(hasAskedNotifications = true) }
            } catch (e: IOException) {
                // At worst, the app asks once more.
                Log.w("AlarmPermissions", "Could not store that the app has asked", e)
            }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = checkNotNull(this[APPLICATION_KEY])
                AlarmPermissionsViewModel(DataStoreSettingsRepository(application.settingsDataStore))
            }
        }
    }
}

@VisibleForTesting
internal fun Context.findAlarmProblem(): AlarmProblem? = alarmProblem(
    canRing = canScheduleExactAlarms(),
    canNotify = canShowRingingNotification(),
    canUseFullScreen = canUseFullScreen(),
)

/** The most serious problem, in the order of [AlarmProblem]. */
@VisibleForTesting
internal fun alarmProblem(
    canRing: Boolean,
    canNotify: Boolean,
    canUseFullScreen: Boolean,
): AlarmProblem? = when {
    !canRing -> AlarmProblem.EXACT_ALARMS
    !canNotify -> AlarmProblem.NOTIFICATIONS
    !canUseFullScreen -> AlarmProblem.FULL_SCREEN
    else -> null
}

/** Before Android 13 only the phone's settings can turn them on, so there is nothing to ask. */
@VisibleForTesting
internal fun Context.needsToAskNotifications(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        !NotificationManagerCompat.from(this).areNotificationsEnabled()

/** Only in Android 12 can the user forbid them. Later versions give the app its own permission. */
private fun Context.canScheduleExactAlarms(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        Build.VERSION.SDK_INT > Build.VERSION_CODES.S_V2 ||
        getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

private fun Context.canShowRingingNotification(): Boolean {
    val manager = NotificationManagerCompat.from(this)
    return manager.areNotificationsEnabled() &&
        manager.getNotificationChannelCompat(RingingNotifier.CHANNEL_RINGING)?.importance !=
        NotificationManagerCompat.IMPORTANCE_NONE
}

private fun Context.canUseFullScreen(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
        getSystemService(NotificationManager::class.java).canUseFullScreenIntent()

/** The phone's screen that solves this problem. */
@VisibleForTesting
internal fun AlarmProblem.settings(context: Context): Intent = when (this) {
    AlarmProblem.EXACT_ALARMS -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, context.packageUri())
    } else {
        notificationSettings(context)
    }
    AlarmProblem.NOTIFICATIONS -> notificationSettings(context)
    AlarmProblem.FULL_SCREEN ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, context.packageUri())
        } else {
            notificationSettings(context)
        }
}

/** Says what is wrong. A tap opens the phone's screen that solves it. */
@Composable
internal fun AlarmProblemRow(
    problem: AlarmProblem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().semantics { role = Role.Button },
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_bell), contentDescription = null)
            Text(
                text = stringResource(problem.message),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/** Explains what the notifications are for, while [AlarmPermissions.isExplaining]. */
@Composable
internal fun NotificationExplanation(permissions: AlarmPermissions, modifier: Modifier = Modifier) {
    if (!permissions.isExplaining) return
    AlertDialog(
        onDismissRequest = permissions.onExplanationCancel,
        confirmButton = {
            TextButton(onClick = permissions.onExplanationAccept) {
                Text(stringResource(R.string.action_accept))
            }
        },
        modifier = modifier,
        dismissButton = {
            TextButton(onClick = permissions.onExplanationCancel) {
                Text(stringResource(R.string.action_cancel))
            }
        },
        title = {
            Text(
                text = stringResource(R.string.alarm_notifications_title),
                modifier = Modifier.semantics { heading() },
            )
        },
        text = { Text(stringResource(R.string.alarm_notifications_reason)) },
    )
}

@Preview(name = "Spanish", locale = "es")
@Preview(name = "Dark", locale = "es", uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "Large text", locale = "es", widthDp = 320, fontScale = 2f)
@Composable
private fun AlarmProblemsPreview() {
    FonkyWatchTheme {
        Surface {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AlarmProblem.entries.forEach { AlarmProblemRow(problem = it, onClick = {}) }
            }
        }
    }
}

@Preview(name = "Spanish", locale = "es")
@Preview(name = "Large text", locale = "es", widthDp = 320, fontScale = 2f)
@Composable
private fun NotificationExplanationPreview() {
    FonkyWatchTheme { NotificationExplanation(AlarmPermissions(isExplaining = true)) }
}
