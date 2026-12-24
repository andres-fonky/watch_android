package com.ynk.software.fonkywatch.ui

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewScreenSizes
import com.ynk.software.fonkywatch.ui.alarms.AlarmsScreen
import com.ynk.software.fonkywatch.ui.clock.ClockScreen
import com.ynk.software.fonkywatch.ui.stopwatch.StopwatchScreen
import com.ynk.software.fonkywatch.ui.theme.FonkyWatchTheme
import com.ynk.software.fonkywatch.ui.timer.TimerScreen

@Composable
fun FonkyWatchApp(modifier: Modifier = Modifier) {
    var currentDestination by rememberSaveable { mutableStateOf(AppDestination.ALARMS) }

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
                    onClick = { currentDestination = destination },
                )
            }
        },
    ) {
        when (currentDestination) {
            AppDestination.ALARMS -> AlarmsScreen()
            AppDestination.STOPWATCH -> StopwatchScreen()
            AppDestination.TIMER -> TimerScreen()
            AppDestination.CLOCK -> ClockScreen()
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
