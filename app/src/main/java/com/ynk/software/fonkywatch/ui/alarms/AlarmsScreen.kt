package com.ynk.software.fonkywatch.ui.alarms

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.ui.components.TitledScreen

@Composable
fun AlarmsScreen(modifier: Modifier = Modifier) {
    TitledScreen(title = stringResource(R.string.alarms_title), modifier = modifier)
}
