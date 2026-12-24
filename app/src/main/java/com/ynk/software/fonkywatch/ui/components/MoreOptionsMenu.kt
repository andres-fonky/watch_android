package com.ynk.software.fonkywatch.ui.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.ynk.software.fonkywatch.R

data class MenuOption(
    @param:StringRes val name: Int,
    @param:DrawableRes val icon: Int,
    val onClick: () -> Unit,
)

/** The three dots button of every screen, with the screen's own [options] and then Settings. */
@Composable
fun MoreOptionsMenu(
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    options: List<MenuOption> = emptyList(),
) {
    var isExpanded by rememberSaveable { mutableStateOf(false) }
    val settings = MenuOption(R.string.settings_title, R.drawable.ic_settings, onOpenSettings)

    // The menu opens next to this box.
    Box(modifier = modifier) {
        IconButton(onClick = { isExpanded = true }) {
            Icon(
                painter = painterResource(R.drawable.ic_more_vert),
                contentDescription = stringResource(R.string.more_options),
            )
        }
        DropdownMenu(expanded = isExpanded, onDismissRequest = { isExpanded = false }) {
            (options + settings).forEach { option ->
                DropdownMenuItem(
                    text = { Text(stringResource(option.name)) },
                    onClick = {
                        isExpanded = false
                        option.onClick()
                    },
                    leadingIcon = {
                        Icon(painter = painterResource(option.icon), contentDescription = null)
                    },
                )
            }
        }
    }
}
