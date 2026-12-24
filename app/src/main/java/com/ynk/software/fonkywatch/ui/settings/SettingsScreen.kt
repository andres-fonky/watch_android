package com.ynk.software.fonkywatch.ui.settings

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.data.AlarmSound
import com.ynk.software.fonkywatch.data.AlarmVolume
import com.ynk.software.fonkywatch.data.AppSettings
import com.ynk.software.fonkywatch.data.UpcomingNotice
import com.ynk.software.fonkywatch.ui.alarms.AlarmProblem
import com.ynk.software.fonkywatch.ui.alarms.OptionListDialog
import com.ynk.software.fonkywatch.ui.alarms.SoundSamplePlayer
import com.ynk.software.fonkywatch.ui.alarms.canShowRingingNotification
import com.ynk.software.fonkywatch.ui.alarms.canUseFullScreen
import com.ynk.software.fonkywatch.ui.alarms.nameRes
import com.ynk.software.fonkywatch.ui.alarms.optionKey
import com.ynk.software.fonkywatch.ui.alarms.rememberSoundSamplePlayer
import com.ynk.software.fonkywatch.ui.alarms.settings
import com.ynk.software.fonkywatch.ui.alarms.soundName
import com.ynk.software.fonkywatch.ui.alarms.soundOptions
import com.ynk.software.fonkywatch.ui.alarms.vibrationName
import com.ynk.software.fonkywatch.ui.alarms.vibrationOptions
import com.ynk.software.fonkywatch.ui.components.TitledScreen
import com.ynk.software.fonkywatch.ui.openPhoneSettings
import com.ynk.software.fonkywatch.ui.theme.FonkyWatchTheme
import kotlin.math.roundToInt

/** The settings that open a list to choose from. */
enum class SettingList {
    LANGUAGE, STYLE, ALARMS_TIME_FORMAT, CLOCK_TIME_FORMAT, FIRST_DAY, START_SCREEN,
    NEW_ALARM_SOUND, NEW_ALARM_VIBRATION, UPCOMING_NOTICE, SNOOZE_TIME, SNOOZE_LIMIT, RING_LIMIT,
    VOLUME_RISE, VOLUME_BUTTONS, FACE_DOWN,
}

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory),
    samplePlayer: SoundSamplePlayer = rememberSoundSamplePlayer(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Saved, because choosing a language recreates the activity with the list open.
    var openList by rememberSaveable { mutableStateOf<SettingList?>(null) }

    val notifications = rememberNotificationAccess()
    val context = LocalContext.current
    var canNotifyRinging by remember(context) {
        mutableStateOf(context.canShowRingingNotification())
    }
    var canUseFullScreen by remember(context) { mutableStateOf(context.canUseFullScreen()) }
    // On every return to the app, because the user can change them in the phone.
    LifecycleResumeEffect(context) {
        canNotifyRinging = context.canShowRingingNotification()
        canUseFullScreen = context.canUseFullScreen()
        onPauseOrDispose {}
    }

    BackHandler(onBack = onBack)
    SettingsScreen(
        uiState = uiState,
        canNotify = notifications.isAllowed,
        canNotifyRinging = canNotifyRinging,
        canUseFullScreen = canUseFullScreen,
        onOpenNotificationSettings = notifications::openPhoneSettings,
        onPermissionClick = { context.openPhoneSettings(it.settings(context)) },
        // Quick taps must not replace the list that is already open.
        onListClick = { list -> if (openList == null) openList = list },
        onAlarmVolumeChange = viewModel::setAlarmVolume,
        onKeepScreenOnChange = { viewModel.updateSettings { copy(keepScreenOnWithStopwatch = it) } },
        onShowHundredthsChange = { viewModel.updateSettings { copy(showStopwatchHundredths = it) } },
        onBack = onBack,
        modifier = modifier,
    )

    // Not while loading, or the list would show the wrong choice.
    openList?.takeUnless { uiState.isLoading }?.let { list ->
        SettingListDialog(
            list = list,
            uiState = uiState,
            viewModel = viewModel,
            samplePlayer = samplePlayer,
            onNotificationsNeeded = notifications::request,
            onClose = { openList = null },
        )
    }
}

@Composable
private fun SettingListDialog(
    list: SettingList,
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    samplePlayer: SoundSamplePlayer,
    onNotificationsNeeded: () -> Unit,
    onClose: () -> Unit,
) {
    val settings = uiState.settings
    val title = stringResource(list.title)
    when (list) {
        SettingList.LANGUAGE -> OptionListDialog(
            title = title,
            options = languageOptions(),
            selectedKey = uiState.language ?: PHONE_LANGUAGE_KEY,
            onSelect = viewModel::setLanguage,
            onClose = onClose,
        )
        SettingList.STYLE -> OptionListDialog(
            title = title,
            options = styleOptions(),
            selectedKey = settings.style.name,
            onSelect = { viewModel.updateSettings { copy(style = it) } },
            onClose = onClose,
        )
        SettingList.ALARMS_TIME_FORMAT -> OptionListDialog(
            title = title,
            options = timeFormatOptions(),
            selectedKey = settings.alarmsTimeFormat.name,
            onSelect = { viewModel.updateSettings { copy(alarmsTimeFormat = it) } },
            onClose = onClose,
        )
        SettingList.CLOCK_TIME_FORMAT -> OptionListDialog(
            title = title,
            options = timeFormatOptions(),
            selectedKey = settings.clockTimeFormat.name,
            onSelect = { viewModel.updateSettings { copy(clockTimeFormat = it) } },
            onClose = onClose,
        )
        SettingList.FIRST_DAY -> OptionListDialog(
            title = title,
            options = firstDayOptions(),
            selectedKey = settings.firstDayOfWeek.name,
            onSelect = { viewModel.updateSettings { copy(firstDayOfWeek = it) } },
            onClose = onClose,
        )
        SettingList.START_SCREEN -> OptionListDialog(
            title = title,
            options = startScreenOptions(),
            selectedKey = settings.startScreen.name,
            onSelect = { viewModel.updateSettings { copy(startScreen = it) } },
            onClose = onClose,
        )
        SettingList.NEW_ALARM_SOUND -> {
            val phoneSounds by viewModel.phoneSounds.collectAsStateWithLifecycle()
            OptionListDialog(
                title = title,
                options = soundOptions(phoneSounds),
                selectedKey = settings.newAlarmSound.optionKey,
                onSelect = { sound ->
                    viewModel.updateSettings { copy(newAlarmSound = sound) }
                    samplePlayer.play(sound)
                },
                onClose = onClose,
            )
            // Closing the list and leaving the app both stop the sample.
            LifecycleStartEffect(samplePlayer) {
                onStopOrDispose { samplePlayer.stop() }
            }
        }
        SettingList.NEW_ALARM_VIBRATION -> OptionListDialog(
            title = title,
            options = vibrationOptions(),
            selectedKey = settings.newAlarmVibration.name,
            onSelect = { viewModel.updateSettings { copy(newAlarmVibration = it) } },
            onClose = onClose,
        )
        SettingList.UPCOMING_NOTICE -> OptionListDialog(
            title = title,
            options = upcomingNoticeOptions(),
            selectedKey = settings.upcomingNotice.name,
            onSelect = { notice ->
                viewModel.setUpcomingNotice(notice)
                if (notice != UpcomingNotice.NONE) onNotificationsNeeded()
            },
            onClose = onClose,
        )
        SettingList.SNOOZE_TIME -> OptionListDialog(
            title = title,
            options = snoozeTimeOptions(),
            selectedKey = settings.snoozeTime.name,
            onSelect = { viewModel.updateSettings { copy(snoozeTime = it) } },
            onClose = onClose,
        )
        SettingList.SNOOZE_LIMIT -> OptionListDialog(
            title = title,
            options = snoozeLimitOptions(),
            selectedKey = settings.snoozeLimit.name,
            onSelect = { viewModel.updateSettings { copy(snoozeLimit = it) } },
            onClose = onClose,
        )
        SettingList.RING_LIMIT -> OptionListDialog(
            title = title,
            options = ringLimitOptions(),
            selectedKey = settings.ringLimit.name,
            onSelect = { viewModel.updateSettings { copy(ringLimit = it) } },
            onClose = onClose,
        )
        SettingList.VOLUME_RISE -> OptionListDialog(
            title = title,
            options = volumeRiseOptions(),
            selectedKey = settings.volumeRise.name,
            onSelect = { viewModel.updateSettings { copy(volumeRise = it) } },
            onClose = onClose,
        )
        SettingList.VOLUME_BUTTONS -> OptionListDialog(
            title = title,
            options = volumeButtonsOptions(),
            selectedKey = settings.volumeButtons.name,
            onSelect = { viewModel.updateSettings { copy(volumeButtons = it) } },
            onClose = onClose,
        )
        SettingList.FACE_DOWN -> OptionListDialog(
            title = title,
            options = faceDownOptions(),
            selectedKey = settings.faceDown.name,
            onSelect = { viewModel.updateSettings { copy(faceDown = it) } },
            onClose = onClose,
        )
    }
}

private val SettingList.title: Int
    get() = when (this) {
        SettingList.LANGUAGE -> R.string.settings_language
        SettingList.STYLE -> R.string.settings_style
        SettingList.ALARMS_TIME_FORMAT -> R.string.settings_time_format_alarms
        SettingList.CLOCK_TIME_FORMAT -> R.string.settings_time_format_clock
        SettingList.FIRST_DAY -> R.string.settings_first_day
        SettingList.START_SCREEN -> R.string.settings_start_screen
        SettingList.NEW_ALARM_SOUND -> R.string.settings_new_alarm_sound
        SettingList.NEW_ALARM_VIBRATION -> R.string.settings_new_alarm_vibration
        SettingList.UPCOMING_NOTICE -> R.string.settings_upcoming_notice
        SettingList.SNOOZE_TIME -> R.string.settings_snooze_time
        SettingList.SNOOZE_LIMIT -> R.string.settings_snooze_limit
        SettingList.RING_LIMIT -> R.string.settings_ring_limit
        SettingList.VOLUME_RISE -> R.string.settings_volume_rise
        SettingList.VOLUME_BUTTONS -> R.string.settings_volume_buttons
        SettingList.FACE_DOWN -> R.string.settings_face_down
    }

/**
 * @param canNotify whether the phone lets the app announce the alarms.
 * @param canNotifyRinging whether it lets the app notify that an alarm rings.
 * @param canUseFullScreen whether a ringing alarm can open its screen by itself.
 */
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    canNotify: Boolean,
    canNotifyRinging: Boolean,
    canUseFullScreen: Boolean,
    onListClick: (SettingList) -> Unit,
    onAlarmVolumeChange: (Int) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onShowHundredthsChange: (Boolean) -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onPermissionClick: (AlarmProblem) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TitledScreen(
        title = stringResource(R.string.settings_title),
        modifier = modifier,
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = stringResource(R.string.action_back),
                )
            }
        },
    ) { innerPadding ->
        if (uiState.isLoading) return@TitledScreen

        val settings = uiState.settings
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(innerPadding),
        ) {
            SectionTitle(stringResource(R.string.settings_general))
            SettingRow(
                list = SettingList.LANGUAGE,
                value = uiState.language?.let(::languageName)
                    ?: stringResource(R.string.settings_language_phone),
                onClick = onListClick,
            )
            SettingRow(SettingList.STYLE, styleName(settings.style), onListClick)
            SettingRow(
                list = SettingList.ALARMS_TIME_FORMAT,
                value = timeFormatName(settings.alarmsTimeFormat),
                onClick = onListClick,
            )
            SettingRow(
                list = SettingList.CLOCK_TIME_FORMAT,
                value = timeFormatName(settings.clockTimeFormat),
                onClick = onListClick,
            )
            SettingRow(
                list = SettingList.FIRST_DAY,
                value = stringResource(settings.firstDayOfWeek.nameRes),
                onClick = onListClick,
            )
            SettingRow(
                list = SettingList.START_SCREEN,
                value = startScreenName(settings.startScreen),
                onClick = onListClick,
            )

            SectionTitle(stringResource(R.string.alarms_title))
            VolumeSetting(volume = uiState.alarmVolume, onLevelChange = onAlarmVolumeChange)
            SettingRow(
                list = SettingList.NEW_ALARM_SOUND,
                value = soundName(settings.newAlarmSound),
                onClick = onListClick,
            )
            SettingRow(
                list = SettingList.NEW_ALARM_VIBRATION,
                value = vibrationName(settings.newAlarmVibration),
                onClick = onListClick,
            )
            SettingRow(
                list = SettingList.UPCOMING_NOTICE,
                value = upcomingNoticeName(settings.upcomingNotice),
                onClick = onListClick,
            )
            if (settings.upcomingNotice != UpcomingNotice.NONE && !canNotify) {
                NotificationsOffRow(onClick = onOpenNotificationSettings)
            }
            SettingRow(
                list = SettingList.SNOOZE_TIME,
                value = snoozeTimeName(settings.snoozeTime),
                onClick = onListClick,
            )
            SettingRow(
                list = SettingList.SNOOZE_LIMIT,
                value = snoozeLimitName(settings.snoozeLimit),
                onClick = onListClick,
            )
            SettingRow(
                list = SettingList.RING_LIMIT,
                value = ringLimitName(settings.ringLimit),
                onClick = onListClick,
            )
            SettingRow(
                list = SettingList.VOLUME_RISE,
                value = volumeRiseName(settings.volumeRise),
                onClick = onListClick,
            )
            SettingRow(
                list = SettingList.VOLUME_BUTTONS,
                value = volumeButtonsName(settings.volumeButtons),
                onClick = onListClick,
            )
            SettingRow(
                list = SettingList.FACE_DOWN,
                value = faceDownName(settings.faceDown),
                onClick = onListClick,
            )
            PermissionRow(
                title = stringResource(R.string.settings_notification_permission),
                isAllowed = canNotifyRinging,
                onClick = { onPermissionClick(AlarmProblem.NOTIFICATIONS) },
            )
            PermissionRow(
                title = stringResource(R.string.settings_full_screen_permission),
                isAllowed = canUseFullScreen,
                onClick = { onPermissionClick(AlarmProblem.FULL_SCREEN) },
            )

            SectionTitle(stringResource(R.string.stopwatch_title))
            SwitchRow(
                title = stringResource(R.string.settings_stopwatch_keep_screen_on),
                isOn = settings.keepScreenOnWithStopwatch,
                onChange = onKeepScreenOnChange,
            )
            SwitchRow(
                title = stringResource(R.string.settings_stopwatch_hundredths),
                isOn = settings.showStopwatchHundredths,
                onChange = onShowHundredthsChange,
            )
        }
    }
}

@Composable
private fun NotificationsOffRow(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Text(
        text = stringResource(R.string.settings_notifications_off),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier
            .padding(start = 16.dp, top = 24.dp, end = 16.dp, bottom = 8.dp)
            .semantics { heading() },
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.titleSmall,
    )
}

/** The name of a setting with its current [value] below. A tap opens its list. */
@Composable
private fun SettingRow(
    list: SettingList,
    value: String,
    onClick: (SettingList) -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingRow(
        title = stringResource(list.title),
        value = value,
        onClick = { onClick(list) },
        modifier = modifier,
    )
}

/** Whether the phone gives a permission. A tap opens the phone's screen that changes it. */
@Composable
private fun PermissionRow(
    title: String,
    isAllowed: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingRow(
        title = title,
        value = stringResource(
            if (isAllowed) {
                R.string.settings_permission_allowed
            } else {
                R.string.settings_permission_not_allowed
            },
        ),
        onClick = onClick,
        modifier = modifier,
        valueColor = if (isAllowed) {
            MaterialTheme.colorScheme.onSurfaceVariant
        } else {
            MaterialTheme.colorScheme.error
        },
    )
}

@Composable
private fun SettingRow(
    title: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = title, style = MaterialTheme.typography.bodyLarge)
        SecondaryText(value, color = valueColor)
    }
}

/** A setting that is on or off. A tap anywhere on the row changes it. */
@Composable
private fun SwitchRow(
    title: String,
    isOn: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = isOn, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
        )
        Switch(checked = isOn, onCheckedChange = null)
    }
}

@Composable
private fun VolumeSetting(
    volume: AlarmVolume,
    onLevelChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val name = stringResource(R.string.settings_alarm_volume)
    val range = volume.range
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(text = name, style = MaterialTheme.typography.bodyLarge)
        SecondaryText(stringResource(R.string.settings_alarm_volume_shared))
        Slider(
            value = volume.level.toFloat(),
            onValueChange = { position ->
                val level = position.roundToInt()
                if (level != volume.level) onLevelChange(level)
            },
            modifier = Modifier.semantics { contentDescription = name },
            enabled = volume.canChange,
            valueRange = range.first.toFloat()..range.last.toFloat(),
            // The stops between both ends.
            steps = (range.last - range.first - 1).coerceAtLeast(0),
        )
    }
}

@Composable
private fun SecondaryText(
    text: String,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Text(
        text = text,
        color = color,
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Preview(name = "Spanish", locale = "es", heightDp = 1700)
@Preview(name = "English", locale = "en", heightDp = 1700)
@Preview(name = "Dark", locale = "es", heightDp = 1700, uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "Large text", locale = "es", widthDp = 320, heightDp = 3200, fontScale = 2f)
@Composable
private fun SettingsPreview() {
    FonkyWatchTheme {
        SettingsScreen(
            uiState = SettingsUiState(
                settings = AppSettings(
                    newAlarmSound = AlarmSound.Custom(uri = "content://sounds/1", name = "Bells"),
                    upcomingNotice = UpcomingNotice.THIRTY_MINUTES,
                ),
                language = "es",
                alarmVolume = AlarmVolume(level = 5, range = 1..7),
                isLoading = false,
            ),
            canNotify = false,
            canNotifyRinging = false,
            canUseFullScreen = true,
            onListClick = {},
            onAlarmVolumeChange = {},
            onKeepScreenOnChange = {},
            onShowHundredthsChange = {},
            onOpenNotificationSettings = {},
            onPermissionClick = {},
            onBack = {},
        )
    }
}
