package com.ynk.software.fonkywatch.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorContrastTest {

    /** The colours of text and of the background it is on, by where the app shows them. */
    private val textPairs = with(DarkColorScheme) {
        mapOf(
            "screen" to (onBackground to background),
            "screen title, alarm card and unselected day" to (onSurface to surface),
            "secondary text and unselected label" to (onSurfaceVariant to surface),
            "Accept and selected day" to (onPrimary to primary),
            "Cancel" to (onTertiary to tertiary),
            "selected label" to (onSecondaryContainer to secondaryContainer),
            "selected menu option" to (secondary to surfaceContainer),
            "other menu options" to (onSurfaceVariant to surfaceContainer),
            "window" to (onSurface to surfaceContainerHigh),
            "secondary text in the window" to (onSurfaceVariant to surfaceContainerHigh),
            "error in the window" to (error to surfaceContainerHigh),
            "unselected day in the window" to (onSurface to surface),
            "text button in the window" to (primary to surfaceContainerHigh),
            "clock numbers" to (onSurface to surfaceContainerHighest),
            "selected clock number" to (onPrimary to primary),
            "selected hour, minutes and AM or PM" to (onPrimaryContainer to primaryContainer),
        )
    }

    @Test
    fun text_hasEnoughContrast() {
        textPairs.forEach { (place, colors) ->
            val (text, background) = colors
            val contrast = contrast(text, background)
            assertTrue("$place: $contrast", contrast >= 4.5f)
        }
    }

    @Test
    fun contrast_ofBlackAndWhite_isTheMaximum() {
        assertEquals(21f, contrast(Color.Black, Color.White), 0.01f)
    }

    /** The WCAG contrast ratio, from 1 to 21. */
    private fun contrast(first: Color, second: Color): Float {
        val luminances = listOf(first.luminance(), second.luminance())
        return (luminances.max() + 0.05f) / (luminances.min() + 0.05f)
    }
}
