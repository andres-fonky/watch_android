package com.ynk.software.fonkywatch.ui.alarms

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.data.Alarm
import com.ynk.software.fonkywatch.ui.components.SwitchRow
import com.ynk.software.fonkywatch.ui.components.TitledScreen
import com.ynk.software.fonkywatch.ui.theme.FonkyWatchTheme
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Every day of the week, from [LocalFirstDayOfWeek] on, with all its alarms. The filters of the list
 * do not apply here.
 *
 * @param now decides the day of the alarms that ring once.
 * @param problem why the alarms may not ring, shown as in the list.
 */
@Composable
fun WeekScreen(
    uiState: AlarmsUiState,
    is24Hour: Boolean,
    now: LocalDateTime,
    showDisabled: Boolean,
    onShowDisabledChange: (Boolean) -> Unit,
    onAlarmClick: (Alarm) -> Unit,
    onShowList: () -> Unit,
    onEditLabels: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    problem: AlarmProblem? = null,
    onProblemClick: () -> Unit = {},
) {
    val firstDay = LocalFirstDayOfWeek.current
    val week = remember(uiState.allAlarms, firstDay, now, showDisabled) {
        weekAlarms(uiState.allAlarms, firstDay, now, showDisabled)
    }
    val cards = week.days.map { it.toCard(uiState.isLoading) } + listOfNotNull(
        WeekCard(R.string.days_once, week.once).takeIf { week.once.isNotEmpty() },
    )

    TitledScreen(
        title = stringResource(R.string.week_title),
        modifier = modifier,
        actions = {
            ActionButton(R.drawable.ic_view_list, R.string.week_close, onShowList)
            AlarmsMenu(onEditLabels = onEditLabels, onOpenSettings = onOpenSettings)
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        val layoutDirection = LocalLayoutDirection.current
        val start = innerPadding.calculateStartPadding(layoutDirection) + ScreenPadding
        val end = innerPadding.calculateEndPadding(layoutDirection) + ScreenPadding
        // Here, because the rows measure their intrinsic height, which this layout does not have.
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val columns = weekColumns(uiState.allAlarms, is24Hour, width = maxWidth - start - end)
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = start,
                    top = innerPadding.calculateTopPadding(),
                    end = end,
                    bottom = innerPadding.calculateBottomPadding() + ScreenPadding,
                ),
                verticalArrangement = Arrangement.spacedBy(CardSpacing),
            ) {
                item(key = "disabled") {
                    SwitchRow(
                        title = stringResource(R.string.week_show_disabled),
                        isOn = showDisabled,
                        onChange = onShowDisabledChange,
                    )
                }
                if (problem != null && uiState.hasAlarms) {
                    item(key = "problem") { AlarmProblemRow(problem, onProblemClick) }
                }
                itemsIndexed(
                    items = cards.chunked(columns),
                    key = { index, _ -> "row:$index" },
                ) { _, rowCards ->
                    WeekRow(rowCards, columns, is24Hour, onAlarmClick)
                }
            }
        }
    }
}

/** A day, or the alarms without one. The [message] is shown when there are no [alarms]. */
private data class WeekCard(
    @param:StringRes val title: Int,
    val alarms: List<Alarm>,
    @param:StringRes val message: Int? = null,
)

private fun WeekDay.toCard(isLoading: Boolean) = WeekCard(
    title = day.nameRes,
    alarms = alarms,
    message = when {
        isLoading || alarms.isNotEmpty() -> null
        hasHidden -> R.string.week_none_active
        else -> R.string.alarms_empty
    },
)

/** Cards as high as the highest of them. */
@Composable
private fun WeekRow(
    cards: List<WeekCard>,
    columns: Int,
    is24Hour: Boolean,
    onAlarmClick: (Alarm) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = MinCardHeight)
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(CardSpacing),
    ) {
        cards.forEach { card ->
            WeekCard(card, is24Hour, onAlarmClick, Modifier.weight(1f).fillMaxHeight())
        }
        repeat(columns - cards.size) { Spacer(Modifier.weight(1f)) }
    }
}

@Composable
private fun WeekCard(
    card: WeekCard,
    is24Hour: Boolean,
    onAlarmClick: (Alarm) -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedCard(
        // TalkBack reads a whole day before the next one.
        modifier = modifier.semantics { isTraversalGroup = true },
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = CardPadding, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = stringResource(card.title),
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp).semantics { heading() },
                textAlign = TextAlign.Center,
                style = dayStyle,
            )
            if (card.message != null) {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Message(text = stringResource(card.message))
                }
            }
            card.alarms.forEach { alarm ->
                key(alarm.id) {
                    AlarmBox(alarm, is24Hour, onClick = { onAlarmClick(alarm) })
                }
            }
        }
    }
}

@Composable
private fun AlarmBox(
    alarm: Alarm,
    is24Hour: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val time = alarmTimeText(alarm.time, is24Hour, LocalConfiguration.current.locales[0])
    val description = alarm.label?.let { stringResource(R.string.week_alarm_description, time, it) }
    val disabled = stringResource(R.string.week_alarm_disabled)
    val colorScheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    Surface(
        // Not the surface with onClick, which cannot say what a tap does.
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .semantics { if (!alarm.isEnabled) stateDescription = disabled }
            .clickable(
                onClickLabel = stringResource(R.string.alarm_edit_title),
                role = Role.Button,
                onClick = onClick,
            ),
        shape = shape,
        // The grey that stands out most from the card in both styles.
        color = if (alarm.isEnabled) colorScheme.surface else colorScheme.outlineVariant,
        contentColor = if (alarm.isEnabled) colorScheme.onSurface else colorScheme.onSurfaceVariant,
        border = BorderStroke(1.dp, colorScheme.outline),
    ) {
        Box(
            modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = AlarmPadding),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = time,
                modifier = Modifier.semantics {
                    if (description != null) contentDescription = description
                },
                maxLines = 1,
                softWrap = false,
                style = timeStyle,
            )
        }
    }
}

/**
 * How many cards fit side by side in [width] without cutting a time or breaking a word. All the
 * [alarms] count, also the hidden ones, so that the switch does not change it.
 */
@Composable
private fun weekColumns(alarms: List<Alarm>, is24Hour: Boolean, width: Dp): Int {
    val locale = LocalConfiguration.current.locales[0]
    val titles = DayOfWeek.entries.map { stringResource(it.nameRes) } +
        stringResource(R.string.days_once)
    val messages = listOf(
        stringResource(R.string.alarms_empty),
        stringResource(R.string.week_none_active),
    )
    val dayStyle = dayStyle
    val timeStyle = timeStyle
    val messageStyle = MaterialTheme.typography.titleMedium
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current

    val neededWidth = remember(
        alarms, is24Hour, locale, titles, messages, dayStyle, timeStyle, messageStyle, measurer,
        density,
    ) {
        fun widest(texts: Iterable<String>, style: TextStyle): Dp = with(density) {
            // One pixel more, because the width of a card is rounded.
            (texts.maxOfOrNull { measurer.measure(it, style, maxLines = 1).size.width } ?: 0)
                .plus(1).toDp()
        }
        val times = alarms.mapTo(mutableSetOf()) { alarmTimeText(it.time, is24Hour, locale) }
        maxOf(
            widest(titles, dayStyle),
            widest(times, timeStyle) + AlarmPadding * 2,
            widest(messages.flatMap { it.split(' ') }, messageStyle),
        ) + CardPadding * 2
    }
    return (MAX_COLUMNS downTo 2).firstOrNull { columns ->
        (width - CardSpacing * (columns - 1)) / columns >= neededWidth
    } ?: 1
}

private val dayStyle: TextStyle
    @Composable get() = MaterialTheme.typography.titleSmall

private val timeStyle: TextStyle
    @Composable get() = MaterialTheme.typography.titleMedium

private const val MAX_COLUMNS = 3

// Small, so that three times of 12 hours fit side by side on a normal phone.
private val ScreenPadding = 8.dp
private val CardSpacing = 6.dp
private val CardPadding = 6.dp
private val AlarmPadding = 6.dp

private val MinCardHeight = 160.dp

private val previewWeekdays = DayOfWeek.entries.take(5).toSet()

private val previewAlarms = listOf(
    Alarm(
        id = 1,
        time = LocalTime.of(8, 30),
        days = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY),
        label = "Deporte",
        isEnabled = false,
    ),
    Alarm(
        id = 2,
        time = LocalTime.of(8, 45),
        days = previewWeekdays,
        label = "Trabajo",
        isEnabled = true,
    ),
    Alarm(
        id = 3,
        time = LocalTime.of(17, 0),
        days = setOf(DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY),
        label = null,
        isEnabled = true,
    ),
    Alarm(
        id = 4,
        time = LocalTime.of(20, 0),
        days = setOf(DayOfWeek.THURSDAY, DayOfWeek.FRIDAY),
        label = null,
        isEnabled = false,
    ),
)

private val previewOnceAlarm = Alarm(
    id = 5,
    time = LocalTime.of(22, 45),
    days = emptySet(),
    label = null,
    isEnabled = false,
)

@Composable
private fun WeekPreview(
    alarms: List<Alarm>,
    is24Hour: Boolean = true,
    showDisabled: Boolean = true,
) {
    FonkyWatchTheme {
        WeekScreen(
            uiState = AlarmsUiState(
                alarms = alarms,
                allAlarms = alarms,
                hasAlarms = alarms.isNotEmpty(),
                isLoading = false,
            ),
            is24Hour = is24Hour,
            now = LocalDateTime.of(2026, 1, 5, 12, 0),
            showDisabled = showDisabled,
            onShowDisabledChange = {},
            onAlarmClick = {},
            onShowList = {},
            onEditLabels = {},
            onOpenSettings = {},
        )
    }
}

@Preview(name = "As in the drawing", locale = "en", widthDp = 360, heightDp = 740)
@Preview(name = "Spanish", locale = "es", widthDp = 360, heightDp = 740)
@Preview(name = "Dark", locale = "es", widthDp = 360, heightDp = 740, uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "Large text", locale = "es", widthDp = 320, heightDp = 1800, fontScale = 2f)
@Composable
private fun WeekDrawingPreview() {
    WeekPreview(previewAlarms)
}

@Preview(name = "12 hours", locale = "es", widthDp = 360, heightDp = 740)
@Preview(name = "12 hours, dark", locale = "en", widthDp = 360, uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "12 hours, large text", locale = "es", widthDp = 320, fontScale = 2f)
@Composable
private fun WeekTwelveHoursPreview() {
    WeekPreview(previewAlarms + previewOnceAlarm, is24Hour = false)
}

@Preview(name = "Disabled hidden", locale = "es", widthDp = 360, heightDp = 740)
@Composable
private fun WeekDisabledHiddenPreview() {
    WeekPreview(previewAlarms.filterNot(Alarm::isEnabled), showDisabled = false)
}

@Preview(name = "Empty", locale = "es", widthDp = 360, heightDp = 740)
@Composable
private fun WeekEmptyPreview() {
    WeekPreview(emptyList())
}
