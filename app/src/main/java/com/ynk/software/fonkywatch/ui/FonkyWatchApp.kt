package com.ynk.software.fonkywatch.ui

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewScreenSizes
import com.ynk.software.fonkywatch.data.AppSettings
import com.ynk.software.fonkywatch.ui.alarms.AlarmsScreen
import com.ynk.software.fonkywatch.ui.alarms.LocalFirstDayOfWeek
import com.ynk.software.fonkywatch.ui.clock.ClockScreen
import com.ynk.software.fonkywatch.ui.settings.SettingsScreen
import com.ynk.software.fonkywatch.ui.stopwatch.StopwatchScreen
import com.ynk.software.fonkywatch.ui.theme.FonkyWatchTheme
import com.ynk.software.fonkywatch.ui.timer.TimerScreen

/** @param settings the start screen is only read when the app opens. */
@Composable
fun FonkyWatchApp(modifier: Modifier = Modifier, settings: AppSettings = AppSettings()) {
    var currentDestination by rememberSaveable { mutableStateOf(settings.startScreen.destination) }
    var isShowingSettings by rememberSaveable { mutableStateOf(false) }

    CompositionLocalProvider(LocalFirstDayOfWeek provides settings.firstDayOfWeek) {
        // Keeps the state of the screens, such as their scroll, while the settings cover them.
        val stateHolder = rememberSaveableStateHolder()
        if (isShowingSettings) {
            SettingsScreen(onBack = { isShowingSettings = false }, modifier = modifier)
        } else {
            stateHolder.SaveableStateProvider("menu") {
                MenuScreens(
                    currentDestination = currentDestination,
                    onDestinationClick = { currentDestination = it },
                    settings = settings,
                    onOpenSettings = { isShowingSettings = true },
                    modifier = modifier,
                )
            }
        }
    }
}

/** The main menu and the screen of the chosen option. */
@Composable
private fun MenuScreens(
    currentDestination: AppDestination,
    onDestinationClick: (AppDestination) -> Unit,
    settings: AppSettings,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    NavigationSuiteScaffold(
        modifier = modifier,
        navigationSuiteItems = {
            AppDestination.entries.forEach { destination ->
                item(
                    icon = {
                        // Decorative: the label next to it already names the option.
                        Icon(painterResource(destination.icon), contentDescription = null)
                    },
                    label = {
                        Text(
                            text = stringResource(destination.label),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    selected = destination == currentDestination,
                    onClick = { onDestinationClick(destination) },
                )
            }
        },
    ) {
        when (currentDestination) {
            AppDestination.ALARMS -> AlarmsScreen(settings = settings, onOpenSettings = onOpenSettings)
            AppDestination.STOPWATCH ->
                StopwatchScreen(settings = settings, onOpenSettings = onOpenSettings)
            AppDestination.TIMER -> TimerScreen(onOpenSettings = onOpenSettings)
            AppDestination.CLOCK -> ClockScreen(onOpenSettings = onOpenSettings)
        }
    }
}

@PreviewScreenSizes
@Preview(name = "Spanish", locale = "es")
@Preview(name = "Dark", locale = "es", uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "Large text", locale = "es", widthDp = 320, fontScale = 2f)
@Composable
private fun FonkyWatchAppPreview() {
    FonkyWatchTheme {
        FonkyWatchApp()
    }
}
