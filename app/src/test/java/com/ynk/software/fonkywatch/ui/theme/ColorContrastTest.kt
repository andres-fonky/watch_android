package com.ynk.software.fonkywatch.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.ynk.software.fonkywatch.ui.alarms.LabelPaletteColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorContrastTest {

    private val schemes = mapOf("light" to LightColorScheme, "dark" to DarkColorScheme)

    /** The colours of text and of the background it is on, by where the app shows them. */
    private fun ColorScheme.textPairs() = mapOf(
        "screen" to (onBackground to background),
        "screen title, alarm card and unselected day" to (onSurface to surface),
        "secondary text and unselected label" to (onSurfaceVariant to surface),
        "Accept, Snooze and selected day" to (onPrimary to primary),
        "Cancel and Stop" to (onTertiary to tertiary),
        "disabled alarm of the week" to (onSurfaceVariant to outlineVariant),
        "warning above the alarms" to (onErrorContainer to errorContainer),
        "selected label" to (onSecondaryContainer to secondaryContainer),
        "name of a group" to (onSurface to surfaceContainerHigh),
        "unselected label in a group" to (onSurfaceVariant to surfaceContainerHigh),
        "name and labels of a selected group" to (onSecondaryContainer to secondaryContainer),
        "selected menu option" to (secondary to surfaceContainer),
        "other menu options" to (onSurfaceVariant to surfaceContainer),
        "menu of the three dots" to (onSurface to surfaceContainer),
        "window" to (onSurface to surfaceContainerHigh),
        "secondary text in the window" to (onSurfaceVariant to surfaceContainerHigh),
        "error in the window" to (error to surfaceContainerHigh),
        "unselected day in the window" to (onSurface to surface),
        "text button in the window" to (primary to surfaceContainerHigh),
        "notice of a deleted alarm" to (inverseOnSurface to inverseSurface),
        "Undo in that notice" to (inversePrimary to inverseSurface),
        "+ button icon" to (onPrimary to primary),
        "clock numbers" to (onSurface to surfaceContainerHighest),
        "selected clock number" to (onPrimary to primary),
        "selected hour, minutes and AM or PM" to (onPrimaryContainer to primaryContainer),
    )

    /** The same for lines and shapes that show where a control is or that it is on. */
    private fun ColorScheme.shapePairs() = mapOf(
        "border of a day or switch" to (outline to surface),
        "border of a day or field in the window" to (outline to surfaceContainerHigh),
        "border of a label in a group" to (outline to surfaceContainerHigh),
        "selected day and switch that is on" to (primary to surface),
        "selected day in the window" to (primary to surfaceContainerHigh),
    )

    @Test
    fun text_hasEnoughContrast() = assertContrast(4.5f) { it.textPairs() }

    @Test
    fun shapes_haveEnoughContrast() = assertContrast(3f) { it.shapePairs() }

    @Test
    fun selectedLabelColor_hasEnoughContrastWithItsMark() {
        LabelPaletteColor.entries.forEach {
            val color = Color(it.argb)
            val contrast = contrast(color.contrastingColor(), color)
            assertTrue("$it: $contrast", contrast >= 4.5f)
        }
    }

    @Test
    fun labelColors_areOpaqueAndDifferent() {
        val colors = LabelPaletteColor.entries.map { Color(it.argb) }
        assertTrue(colors.all { it.alpha == 1f })
        assertEquals(colors, colors.distinct())
    }

    @Test
    fun contrast_ofBlackAndWhite_isTheMaximum() {
        assertEquals(21f, contrast(Color.Black, Color.White), 0.01f)
    }

    private fun assertContrast(
        minimum: Float,
        pairsOf: (ColorScheme) -> Map<String, Pair<Color, Color>>,
    ) {
        schemes.forEach { (style, scheme) ->
            pairsOf(scheme).forEach { (place, colors) ->
                val contrast = contrast(colors.first, colors.second)
                assertTrue("$style, $place: $contrast", contrast >= minimum)
            }
        }
    }

    /** The WCAG contrast ratio, from 1 to 21. */
    private fun contrast(first: Color, second: Color): Float {
        val luminances = listOf(first.luminance(), second.luminance())
        return (luminances.max() + 0.05f) / (luminances.min() + 0.05f)
    }
}
