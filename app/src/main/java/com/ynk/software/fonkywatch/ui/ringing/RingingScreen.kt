package com.ynk.software.fonkywatch.ui.ringing

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.data.Alarm
import com.ynk.software.fonkywatch.ui.alarms.alarmTimeText
import com.ynk.software.fonkywatch.ui.theme.FonkyWatchTheme
import java.time.LocalTime

/**
 * The current time, the ringing [alarms] and the two buttons, which apply to all of them. Without
 * [canSnooze] there is only the one that stops them.
 */
@Composable
fun RingingScreen(
    alarms: List<Alarm>,
    now: LocalTime,
    is24Hour: Boolean,
    canSnooze: Boolean,
    onSnooze: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(modifier = Modifier.safeDrawingPadding().padding(16.dp)) {
            if (maxWidth > maxHeight) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RingingAlarms(alarms, now, is24Hour, Modifier.weight(1f).fillMaxHeight())
                    RingingButtons(
                        canSnooze = canSnooze,
                        onSnooze = onSnooze,
                        onStop = onStop,
                        modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    )
                }
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    RingingAlarms(alarms, now, is24Hour, Modifier.weight(1f).fillMaxWidth())
                    RingingButtons(canSnooze, onSnooze, onStop, Modifier.widthIn(max = 480.dp))
                }
            }
        }
    }
}

/** With several alarms, each one also shows its own time. */
@Composable
private fun RingingAlarms(
    alarms: List<Alarm>,
    now: LocalTime,
    is24Hour: Boolean,
    modifier: Modifier = Modifier,
) {
    val locale = LocalConfiguration.current.locales[0]
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        Text(
            text = alarmTimeText(now, is24Hour, locale),
            modifier = Modifier.fillMaxWidth(),
            // As large as fits in one line, also with AM or PM and large text.
            autoSize = TextAutoSize.StepBased(minFontSize = 24.sp, maxFontSize = 112.sp),
            maxLines = 1,
            style = MaterialTheme.typography.displayLarge.copy(
                lineHeight = 1.1.em,
                textAlign = TextAlign.Center,
            ),
        )
        alarms.forEach { alarm ->
            val label = alarm.label
            val text = when {
                alarms.size == 1 -> label
                label == null -> alarmTimeText(alarm.time, is24Hour, locale)
                else -> stringResource(
                    R.string.ringing_alarm,
                    alarmTimeText(alarm.time, is24Hour, locale),
                    label,
                )
            }
            if (text != null) {
                Text(
                    text = text,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.headlineSmall,
                )
            }
        }
    }
}

/**
 * The buttons differ in colour, size, icon and place. Snooze is the larger one and the easiest to
 * reach with the thumb, because pressing it by mistake is harmless: the alarm rings again.
 */
@Composable
private fun RingingButtons(
    canSnooze: Boolean,
    onSnooze: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(24.dp)) {
        RingingButton(
            text = stringResource(R.string.action_stop),
            icon = R.drawable.ic_stop,
            onClick = onStop,
            containerColor = MaterialTheme.colorScheme.tertiary,
            contentColor = MaterialTheme.colorScheme.onTertiary,
            minHeight = 72.dp,
        )
        if (canSnooze) {
            RingingButton(
                text = stringResource(R.string.action_snooze),
                icon = R.drawable.ic_timer,
                onClick = onSnooze,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                minHeight = 112.dp,
            )
        }
    }
}

@Composable
private fun RingingButton(
    text: String,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    containerColor: Color,
    contentColor: Color,
    minHeight: Dp,
) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = minHeight),
        shape = MaterialTheme.shapes.extraLarge,
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
        ),
    ) {
        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(32.dp))
        Spacer(Modifier.width(12.dp))
        Text(
            text = text,
            autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = 28.sp),
            maxLines = 1,
            style = MaterialTheme.typography.headlineMedium,
        )
    }
}

private val previewAlarm = Alarm(
    id = 1,
    time = LocalTime.of(8, 30),
    days = emptySet(),
    label = "Trabajo",
    isEnabled = true,
)

private val previewAlarms = listOf(
    previewAlarm,
    previewAlarm.copy(id = 2, time = LocalTime.of(8, 35), label = "Tomar la medicina del desayuno"),
    previewAlarm.copy(id = 3, time = LocalTime.of(8, 35), label = null),
)

@Composable
private fun RingingPreview(
    alarms: List<Alarm>,
    is24Hour: Boolean = true,
    canSnooze: Boolean = true,
) {
    FonkyWatchTheme {
        RingingScreen(
            alarms = alarms,
            now = LocalTime.of(8, 36),
            is24Hour = is24Hour,
            canSnooze = canSnooze,
            onSnooze = {},
            onStop = {},
        )
    }
}

@Preview(name = "Spanish", locale = "es")
@Preview(name = "English", locale = "en")
@Preview(name = "Dark", locale = "es", uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "Landscape", locale = "es", widthDp = 640, heightDp = 320)
@Composable
private fun RingingOnePreview() {
    RingingPreview(listOf(previewAlarm))
}

@Preview(locale = "es")
@Composable
private fun RingingWithoutLabelPreview() {
    RingingPreview(listOf(previewAlarm.copy(label = null)))
}

@Preview(locale = "es")
@Composable
private fun RingingWithoutSnoozePreview() {
    RingingPreview(listOf(previewAlarm), canSnooze = false)
}

@Preview(name = "Spanish", locale = "es")
@Preview(name = "Large text", locale = "es", widthDp = 320, heightDp = 568, fontScale = 2f)
@Preview(name = "Landscape", locale = "es", widthDp = 568, heightDp = 320, fontScale = 2f)
@Composable
private fun RingingSeveralPreview() {
    RingingPreview(previewAlarms, is24Hour = false)
}
