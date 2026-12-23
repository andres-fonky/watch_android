package com.ynk.software.fonkywatch.ui.theme

import android.content.Context
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.view.ContextThemeWrapper
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ynk.software.fonkywatch.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FonkyWatchThemeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val lightPhone = phoneContext(Configuration.UI_MODE_NIGHT_NO)
    private val darkPhone = phoneContext(Configuration.UI_MODE_NIGHT_YES)

    @Test
    fun withoutAForcedStyle_followsThePhone() {
        val schemes = schemesOn(lightPhone, darkPhone) { content -> FonkyWatchTheme(content = content) }

        assertScheme(LightColorScheme, schemes[0])
        assertScheme(DarkColorScheme, schemes[1])
    }

    @Test
    fun forcedLight_isLightOnEveryPhone() {
        val schemes = schemesOn(lightPhone, darkPhone) { content ->
            FonkyWatchTheme(isDark = false, content = content)
        }

        schemes.forEach { assertScheme(LightColorScheme, it) }
    }

    @Test
    fun forcedDark_isDarkOnEveryPhone() {
        val schemes = schemesOn(lightPhone, darkPhone) { content ->
            FonkyWatchTheme(isDark = true, content = content)
        }

        schemes.forEach { assertScheme(DarkColorScheme, it) }
    }

    @Test
    fun windowBackground_isTheThemeBackgroundOfThePhonesMode() {
        assertEquals(LightColorScheme.background.toArgb(), windowBackground(lightPhone))
        assertEquals(DarkColorScheme.background.toArgb(), windowBackground(darkPhone))
    }

    /** The colours that [theme] gives on each of the [phones], in the same order. */
    private fun schemesOn(
        vararg phones: Context,
        theme: @Composable (content: @Composable () -> Unit) -> Unit,
    ): List<ColorScheme> {
        val schemes = mutableMapOf<Context, ColorScheme>()
        composeRule.setContent {
            phones.forEach { phone ->
                CompositionLocalProvider(
                    LocalContext provides phone,
                    LocalConfiguration provides phone.resources.configuration,
                ) {
                    theme { schemes[phone] = MaterialTheme.colorScheme }
                }
            }
        }
        return composeRule.runOnIdle { phones.map(schemes::getValue) }
    }

    /** Compared as text because ColorScheme has no equals. */
    private fun assertScheme(expected: ColorScheme, actual: ColorScheme) =
        assertEquals(expected.toString(), actual.toString())

    private fun windowBackground(phone: Context): Int {
        val attributes = ContextThemeWrapper(phone, R.style.Theme_FonkyWatch)
            .obtainStyledAttributes(intArrayOf(android.R.attr.windowBackground))
        val background = attributes.getDrawable(0) as ColorDrawable
        attributes.recycle()
        return background.color
    }

    private fun phoneContext(nightMode: Int): Context {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val configuration = Configuration(context.resources.configuration)
        configuration.uiMode =
            (configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or nightMode
        return context.createConfigurationContext(configuration)
    }
}
