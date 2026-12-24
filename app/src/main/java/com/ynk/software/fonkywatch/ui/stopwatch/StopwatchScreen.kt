package com.ynk.software.fonkywatch.ui.stopwatch

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.data.AppSettings
import com.ynk.software.fonkywatch.data.Lap
import com.ynk.software.fonkywatch.data.Stopwatch
import com.ynk.software.fonkywatch.ui.components.MoreOptionsMenu
import com.ynk.software.fonkywatch.ui.components.TitledScreen
import com.ynk.software.fonkywatch.ui.theme.FonkyWatchTheme

@Composable
fun StopwatchScreen(
    settings: AppSettings,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: StopwatchViewModel = viewModel(factory = StopwatchViewModel.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    StopwatchScreen(
        uiState = uiState,
        settings = settings,
        getNow = viewModel.getNow,
        onStart = viewModel::start,
        onPause = viewModel::pause,
        onLap = viewModel::addLap,
        onReset = viewModel::reset,
        onOpenSettings = onOpenSettings,
        modifier = modifier,
    )
}

/** While it loads it shows only the title, because a zero would flash before the real time. */
@Composable
fun StopwatchScreen(
    uiState: StopwatchUiState,
    settings: AppSettings,
    getNow: () -> Long,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onLap: () -> Unit,
    onReset: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val keepsScreenOn =
        settings.keepScreenOnWithStopwatch && !uiState.isLoading && uiState.stopwatch.isRunning
    TitledScreen(
        title = stringResource(R.string.stopwatch_title),
        modifier = if (keepsScreenOn) modifier.keepScreenOn() else modifier,
        actions = { MoreOptionsMenu(onOpenSettings = onOpenSettings) },
    ) { innerPadding ->
        if (!uiState.isLoading) {
            StopwatchContent(
                stopwatch = uiState.stopwatch,
                showHundredths = settings.showStopwatchHundredths,
                getNow = getNow,
                onStart = onStart,
                onPause = onPause,
                onLap = onLap,
                onReset = onReset,
                modifier = Modifier.padding(innerPadding),
            )
        }
    }
}

@Composable
private fun StopwatchContent(
    stopwatch: Stopwatch,
    showHundredths: Boolean,
    getNow: () -> Long,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onLap: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val getElapsed = rememberElapsed(stopwatch, getNow)
    val laps = remember(stopwatch) { stopwatch.laps }
    // Outside the two layouts, so that rotating the phone keeps the place in the list.
    val lapsState = rememberLapsState(laps.size)
    BoxWithConstraints(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        if (maxWidth > maxHeight) {
            Row(
                modifier = Modifier.widthIn(max = 1000.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Box(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        StopwatchTime(getElapsed, showHundredths)
                        StopwatchButtons(stopwatch, onStart, onPause, onLap, onReset)
                    }
                }
                LapList(laps, lapsState, showHundredths, Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Column(
                modifier = Modifier.widthIn(max = 600.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                StopwatchTime(getElapsed, showHundredths)
                StopwatchButtons(stopwatch, onStart, onPause, onLap, onReset)
                LapList(laps, lapsState, showHundredths, Modifier.weight(1f))
            }
        }
    }
}

/**
 * The elapsed time, which changes on every frame while the [stopwatch] runs. It is a function so
 * that only the text that calls it is composed again.
 */
@Composable
private fun rememberElapsed(stopwatch: Stopwatch, getNow: () -> Long): () -> Long {
    val currentGetNow by rememberUpdatedState(getNow)
    // Read again with each change, so that the first frame after it is already right.
    val now = remember(stopwatch) { mutableLongStateOf(getNow()) }
    if (stopwatch.isRunning) {
        LaunchedEffect(now) {
            while (true) {
                withInfiniteAnimationFrameMillis { now.longValue = currentGetNow() }
            }
        }
    }
    return remember(stopwatch) { { stopwatch.elapsedAt(now.longValue) } }
}

/** Goes to the top when a lap is added, but not when the screen opens or the phone rotates. */
@Composable
private fun rememberLapsState(lapCount: Int): LazyListState {
    val state = rememberLazyListState()
    var shownCount by rememberSaveable { mutableIntStateOf(lapCount) }
    SideEffect {
        // Otherwise the list keeps the same laps in sight, and the new one is above them.
        if (lapCount > shownCount) state.requestScrollToItem(0)
        shownCount = lapCount
    }
    return state
}

@Composable
private fun StopwatchTime(
    getElapsed: () -> Long,
    showHundredths: Boolean,
    modifier: Modifier = Modifier,
) {
    val locale = LocalConfiguration.current.locales[0]
    // Composed again only when the text changes: once a second without hundredths.
    val text by remember(getElapsed, locale, showHundredths) {
        derivedStateOf { stopwatchTimeText(getElapsed(), locale, showHundredths) }
    }
    Text(
        text = text,
        modifier = modifier.fillMaxWidth(),
        // As large as fits in one line, also with hours and large text.
        autoSize = TextAutoSize.StepBased(minFontSize = 16.sp, maxFontSize = 112.sp),
        maxLines = 1,
        style = MaterialTheme.typography.displayLarge.copy(
            lineHeight = 1.1.em,
            textAlign = TextAlign.Center,
            fontFeatureSettings = TABULAR_DIGITS,
        ),
    )
}

@Composable
private fun StopwatchButtons(
    stopwatch: Stopwatch,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onLap: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        val tonalColors = ButtonDefaults.filledTonalButtonColors()
        if (stopwatch.isRunning || stopwatch.isZero) {
            StopwatchButton(
                text = stringResource(R.string.action_lap),
                icon = R.drawable.ic_flag,
                onClick = onLap,
                colors = tonalColors,
                modifier = Modifier.weight(1f),
                enabled = stopwatch.isRunning,
            )
        } else {
            StopwatchButton(
                text = stringResource(R.string.action_reset),
                icon = R.drawable.ic_restart,
                onClick = onReset,
                colors = tonalColors,
                modifier = Modifier.weight(1f),
            )
        }
        StopwatchButton(
            text = stringResource(
                if (stopwatch.isRunning) R.string.action_pause else R.string.action_start,
            ),
            icon = if (stopwatch.isRunning) R.drawable.ic_pause else R.drawable.ic_play,
            onClick = if (stopwatch.isRunning) onPause else onStart,
            colors = ButtonDefaults.buttonColors(),
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun StopwatchButton(
    text: String,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    colors: ButtonColors,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 88.dp),
        enabled = enabled,
        shape = MaterialTheme.shapes.extraLarge,
        colors = colors,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
    ) {
        val labelHeight = with(LocalDensity.current) { MaxLabelSize.toDp() } * 1.4f
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(32.dp))
            // As tall as the largest label, so that both buttons have the same height.
            Box(Modifier.height(labelHeight), contentAlignment = Alignment.Center) {
                Text(
                    text = text,
                    autoSize = TextAutoSize.StepBased(10.sp, MaxLabelSize),
                    maxLines = 1,
                    style = MaterialTheme.typography.titleLarge.copy(lineHeight = 1.2.em),
                )
            }
        }
    }
}

/** Nothing if there are no [laps]. */
@Composable
private fun LapList(
    laps: List<Lap>,
    state: LazyListState,
    showHundredths: Boolean,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier) {
        if (laps.isEmpty()) return@BoxWithConstraints
        val locale = LocalConfiguration.current.locales[0]
        val lapTitle = stringResource(R.string.stopwatch_lap)
        val timeTitle = stringResource(R.string.stopwatch_lap_time)
        val totalTitle = stringResource(R.string.stopwatch_lap_total)
        val columnWidth = (maxWidth - LapColumnSpacing * 2) / (LAP_NUMBER_WEIGHT + 2)
        val numberWidth = columnWidth * LAP_NUMBER_WEIGHT
        val titleStyle = fittingStyle(
            MaterialTheme.typography.labelLarge,
            lapTitle to numberWidth,
            timeTitle to columnWidth,
            totalTitle to columnWidth,
        )
        // The newest lap has the longest number and total, and no lap is longer than the total.
        val rowStyle = fittingStyle(
            MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = TABULAR_DIGITS),
            laps.first().number.toString() to numberWidth,
            stopwatchTimeText(laps.first().total, locale, showHundredths) to columnWidth,
        )
        Column {
            LapRow(
                number = lapTitle,
                time = timeTitle,
                total = totalTitle,
                style = titleStyle.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                modifier = Modifier.semantics(mergeDescendants = true) {},
            )
            HorizontalDivider()
            LazyColumn(state = state, contentPadding = PaddingValues(bottom = 16.dp)) {
                items(laps, key = Lap::number) { lap ->
                    val time = stopwatchTimeText(lap.time, locale, showHundredths)
                    val total = stopwatchTimeText(lap.total, locale, showHundredths)
                    val description =
                        stringResource(R.string.stopwatch_lap_description, lap.number, time, total)
                    LapRow(
                        number = lap.number.toString(),
                        time = time,
                        total = total,
                        style = rowStyle,
                        modifier = Modifier.clearAndSetSemantics {
                            contentDescription = description
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun LapRow(
    number: String,
    time: String,
    total: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(LapColumnSpacing),
    ) {
        Text(number, Modifier.weight(LAP_NUMBER_WEIGHT), maxLines = 1, style = style)
        Text(time, Modifier.weight(1f), textAlign = TextAlign.End, maxLines = 1, style = style)
        Text(total, Modifier.weight(1f), textAlign = TextAlign.End, maxLines = 1, style = style)
    }
}

/**
 * [style], or a smaller one if one of the [texts] is wider than its column. All the rows share it,
 * while `autoSize` would give each text its own size.
 */
@Composable
private fun fittingStyle(style: TextStyle, vararg texts: Pair<String, Dp>): TextStyle {
    val measurer = rememberTextMeasurer()
    return with(LocalDensity.current) {
        val scale = texts.minOf { (text, width) ->
            // One pixel less, because the measured width is rounded.
            (width.toPx() - 1) / measurer.measure(text, style, maxLines = 1).size.width
        }
        // Through pixels, because sp are not proportional with large text.
        if (scale < 1) {
            style.copy(
                fontSize = (style.fontSize.toPx() * scale).toSp(),
                letterSpacing = 0.sp,
            )
        } else {
            style
        }
    }
}

/** All the digits as wide as each other, so that the time does not move while it changes. */
private const val TABULAR_DIGITS = "tnum"

/** The width of the column with the number, where the ones with times are 1. */
private const val LAP_NUMBER_WEIGHT = 0.6f

private val LapColumnSpacing = 8.dp

private val MaxLabelSize = 22.sp

private val previewRunning = Stopwatch(
    runningSince = 0,
    lapTotals = listOf(12_340, 31_050, 62_340),
)

private val previewPausedWithHours = Stopwatch(
    accumulated = 3_723_456,
    lapTotals = List(12) { (it + 1) * 310_120L },
)

@Composable
private fun StopwatchPreview(stopwatch: Stopwatch, settings: AppSettings = AppSettings()) {
    FonkyWatchTheme {
        StopwatchScreen(
            uiState = StopwatchUiState(stopwatch, isLoading = false),
            settings = settings,
            getNow = { 75_430 },
            onStart = {},
            onPause = {},
            onLap = {},
            onReset = {},
            onOpenSettings = {},
        )
    }
}

@Preview(name = "Spanish", locale = "es")
@Preview(name = "English", locale = "en")
@Composable
private fun StopwatchZeroPreview() {
    StopwatchPreview(Stopwatch())
}

@Preview(name = "Spanish", locale = "es")
@Preview(name = "English", locale = "en")
@Preview(name = "Dark", locale = "es", uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "Landscape", locale = "es", widthDp = 640, heightDp = 320)
@Composable
private fun StopwatchRunningPreview() {
    StopwatchPreview(previewRunning)
}

@Preview(name = "Spanish", locale = "es")
@Preview(name = "English", locale = "en")
@Preview(name = "Dark", locale = "es", uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "Large text", locale = "es", widthDp = 320, heightDp = 568, fontScale = 2f)
@Preview(name = "Landscape", locale = "es", widthDp = 568, heightDp = 320, fontScale = 2f)
@Composable
private fun StopwatchPausedPreview() {
    StopwatchPreview(previewPausedWithHours)
}

@Preview(name = "Spanish", locale = "es")
@Preview(name = "Large text", locale = "es", widthDp = 320, heightDp = 568, fontScale = 2f)
@Composable
private fun StopwatchWithoutHundredthsPreview() {
    StopwatchPreview(previewRunning, AppSettings(showStopwatchHundredths = false))
}
