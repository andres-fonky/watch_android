package com.ynk.software.fonkywatch.ui.alarms

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * A full-width button with the [value], if any, at the right, or below the [name] when it does not
 * fit.
 */
@Composable
internal fun OptionButton(
    @DrawableRes icon: Int,
    name: String,
    value: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    OptionButton(
        leading = { Icon(painter = painterResource(icon), contentDescription = null) },
        name = name,
        value = value,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
    )
}

/** The same button with any [leading] content of the size of an icon. */
@Composable
internal fun OptionButton(
    leading: @Composable () -> Unit,
    name: String,
    value: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    ) {
        leading()
        FlowRow(
            modifier = Modifier.weight(1f).padding(start = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = name, modifier = Modifier.padding(end = 8.dp))
            if (value != null) {
                Text(
                    text = value,
                    color = if (enabled) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        LocalContentColor.current
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
