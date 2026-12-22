package com.ynk.software.fonkywatch.ui.clock

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.ui.components.TitledScreen

@Composable
fun ClockScreen(modifier: Modifier = Modifier) {
    TitledScreen(title = stringResource(R.string.clock_title), modifier = modifier)
}
