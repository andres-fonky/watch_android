package com.ynk.software.fonkywatch.ui.alarms

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.ui.theme.FonkyWatchTheme
import com.ynk.software.fonkywatch.ui.theme.LabelBlue
import com.ynk.software.fonkywatch.ui.theme.LabelBrown
import com.ynk.software.fonkywatch.ui.theme.LabelGray
import com.ynk.software.fonkywatch.ui.theme.LabelGreen
import com.ynk.software.fonkywatch.ui.theme.LabelLightBlue
import com.ynk.software.fonkywatch.ui.theme.LabelLime
import com.ynk.software.fonkywatch.ui.theme.LabelOrange
import com.ynk.software.fonkywatch.ui.theme.LabelPink
import com.ynk.software.fonkywatch.ui.theme.LabelPurple
import com.ynk.software.fonkywatch.ui.theme.LabelRed
import com.ynk.software.fonkywatch.ui.theme.LabelTeal
import com.ynk.software.fonkywatch.ui.theme.LabelYellow
import com.ynk.software.fonkywatch.ui.theme.contrastingColor

/** The colors to offer for a label, in the order to show them. */
internal enum class LabelPaletteColor(@param:StringRes val nameRes: Int, color: Color) {
    RED(R.string.color_red, LabelRed),
    ORANGE(R.string.color_orange, LabelOrange),
    YELLOW(R.string.color_yellow, LabelYellow),
    LIME(R.string.color_lime, LabelLime),
    GREEN(R.string.color_green, LabelGreen),
    TEAL(R.string.color_teal, LabelTeal),
    LIGHT_BLUE(R.string.color_light_blue, LabelLightBlue),
    BLUE(R.string.color_blue, LabelBlue),
    PURPLE(R.string.color_purple, LabelPurple),
    PINK(R.string.color_pink, LabelPink),
    BROWN(R.string.color_brown, LabelBrown),
    GRAY(R.string.color_gray, LabelGray),
    ;

    val argb: Int = color.toArgb()
}

/** The name of [color], in ARGB, or of none for null. Outside the palette, it is a general name. */
@Composable
internal fun labelColorName(color: Int?): String = stringResource(
    if (color == null) {
        R.string.label_color_none
    } else {
        LabelPaletteColor.entries.find { it.argb == color }?.nameRes ?: R.string.label_color_other
    },
)

/**
 * The window to choose the color of a label. It stays open after a choice, until [onClose].
 *
 * @param selectedColor an ARGB color, or null for none. If it is not in the palette, nothing is
 * selected.
 */
@Composable
internal fun LabelColorDialog(
    selectedColor: Int?,
    onSelect: (Int?) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(onClick = onClose) { Text(stringResource(R.string.action_close)) }
        },
        modifier = modifier,
        title = {
            Text(
                text = stringResource(R.string.label_color),
                modifier = Modifier.semantics { heading() },
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OptionRow(
                    name = labelColorName(null),
                    isSelected = selectedColor == null,
                    onClick = { onSelect(null) },
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement =
                        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    maxItemsInEachRow = 4,
                ) {
                    LabelPaletteColor.entries.forEach { color ->
                        ColorOption(
                            color = color,
                            isSelected = color.argb == selectedColor,
                            onClick = { onSelect(color.argb) },
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun ColorOption(
    color: LabelPaletteColor,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val name = stringResource(color.nameRes)
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        ColorSwatch(color = color.argb, modifier = Modifier.size(40.dp))
        if (isSelected) {
            Icon(
                painter = painterResource(R.drawable.ic_check),
                contentDescription = null,
                tint = Color(color.argb).contrastingColor(),
            )
        }
    }
}

/** A circle of [color], in ARGB, or an empty one for null. Its outline shows it in both styles. */
@Composable
internal fun ColorSwatch(color: Int?, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .background(if (color == null) Color.Transparent else Color(color), CircleShape)
            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
    )
}

@Composable
private fun LabelColorPreview(selectedColor: Int?) {
    FonkyWatchTheme {
        LabelColorDialog(selectedColor = selectedColor, onSelect = {}, onClose = {})
    }
}

@Preview(name = "Color", locale = "es")
@Preview(name = "Color, dark", locale = "es", uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "Color, large text", locale = "es", widthDp = 320, fontScale = 2f)
@Composable
private fun LabelColorChosenPreview() {
    LabelColorPreview(LabelPaletteColor.BLUE.argb)
}

@Preview(name = "No color", locale = "es")
@Preview(name = "No color, dark", locale = "es", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun LabelColorNonePreview() {
    LabelColorPreview(null)
}
