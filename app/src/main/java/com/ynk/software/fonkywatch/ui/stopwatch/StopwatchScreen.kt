package com.ynk.software.fonkywatch.ui.stopwatch

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.ui.components.MoreOptionsMenu
import com.ynk.software.fonkywatch.ui.components.TitledScreen

@Composable
fun StopwatchScreen(onOpenSettings: () -> Unit, modifier: Modifier = Modifier) {
    TitledScreen(
        title = stringResource(R.string.stopwatch_title),
        modifier = modifier,
        actions = { MoreOptionsMenu(onOpenSettings = onOpenSettings) },
    )
}
