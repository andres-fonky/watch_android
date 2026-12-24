package com.ynk.software.fonkywatch.ui.alarms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.ynk.software.fonkywatch.R

/** A window over the screen for an [EditorFrame]. Back calls [onDismiss]; a tap outside does nothing. */
@Composable
internal fun EditorWindow(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        // Without decorFitsSystemWindows = false the keyboard insets do not reach the content.
        properties = DialogProperties(
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        LightBarIcons()
        Box(
            // The safe area includes the keyboard.
            modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(8.dp),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}

/**
 * A dialog has its own window, which covers the bars. The shade behind it darkens both styles, so
 * the icons of the bars must always be light.
 */
@Composable
private fun LightBarIcons() {
    val view = LocalView.current
    LaunchedEffect(view) {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@LaunchedEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
    }
}

/** The surface of an [EditorWindow]: a title, the [content], which scrolls, and the two buttons. */
@Composable
internal fun EditorFrame(
    title: String,
    onAccept: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    isAcceptEnabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        // With the keyboard open in landscape, a fixed title and buttons would leave no room.
        val scrollsWhole = maxHeight < MIN_HEIGHT_FOR_FIXED_PARTS
        Surface(
            modifier = Modifier.widthIn(max = 480.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(modifier = Modifier.padding(vertical = 12.dp)) {
                if (!scrollsWhole) EditorTitle(title)
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (scrollsWhole) EditorTitle(title)
                    content()
                    if (scrollsWhole) EditorButtons(onAccept, onCancel, isAcceptEnabled)
                }
                if (!scrollsWhole) EditorButtons(onAccept, onCancel, isAcceptEnabled)
            }
        }
    }
}

private val MIN_HEIGHT_FOR_FIXED_PARTS = 320.dp

@Composable
private fun EditorTitle(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .semantics { heading() },
        style = MaterialTheme.typography.headlineSmall,
    )
}

@Composable
private fun EditorButtons(
    onAccept: () -> Unit,
    onCancel: () -> Unit,
    isAcceptEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    // Accept goes before Cancel on purpose, as in the design.
    FlowRow(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
    ) {
        Button(onClick = onAccept, enabled = isAcceptEnabled) {
            Text(stringResource(R.string.action_accept))
        }
        Button(
            onClick = onCancel,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.tertiary,
                contentColor = MaterialTheme.colorScheme.onTertiary,
            ),
        ) {
            Text(stringResource(R.string.action_cancel))
        }
    }
}

@Composable
internal fun DeleteButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(
        onClick = onClick,
        modifier = modifier,
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
    ) {
        Text(stringResource(R.string.action_delete))
    }
}
