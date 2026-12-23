package com.ynk.software.fonkywatch.ui.theme

import android.content.Context
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.view.ContextThemeWrapper
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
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
    fun colors_areTheSameInLightAndDarkMode() {
        val schemes = mutableMapOf<Context, ColorScheme>()
        composeRule.setContent {
            listOf(lightPhone, darkPhone).forEach { phone ->
                CompositionLocalProvider(
                    LocalContext provides phone,
                    LocalConfiguration provides phone.resources.configuration,
                ) {
                    FonkyWatchTheme { schemes[phone] = MaterialTheme.colorScheme }
                }
            }
        }

        composeRule.runOnIdle {
            // Compared as text because ColorScheme has no equals.
            assertEquals(DarkColorScheme.toString(), schemes[lightPhone].toString())
            assertEquals(DarkColorScheme.toString(), schemes[darkPhone].toString())
        }
    }

    @Test
    fun windowBackground_isTheThemeBackground() {
        listOf(lightPhone, darkPhone).forEach { phone ->
            val attributes = ContextThemeWrapper(phone, R.style.Theme_FonkyWatch)
                .obtainStyledAttributes(intArrayOf(android.R.attr.windowBackground))
            val background = attributes.getDrawable(0) as ColorDrawable
            attributes.recycle()

            assertEquals(DarkColorScheme.background.toArgb(), background.color)
        }
    }

    private fun phoneContext(nightMode: Int): Context {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val configuration = Configuration(context.resources.configuration)
        configuration.uiMode =
            (configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or nightMode
        return context.createConfigurationContext(configuration)
    }
}
