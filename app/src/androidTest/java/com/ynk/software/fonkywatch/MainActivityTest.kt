package com.ynk.software.fonkywatch

import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.view.Window
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ynk.software.fonkywatch.data.AppStyle
import com.ynk.software.fonkywatch.data.DataStoreSettingsRepository
import com.ynk.software.fonkywatch.data.settingsDataStore
import com.ynk.software.fonkywatch.ui.theme.DarkColorScheme
import com.ynk.software.fonkywatch.ui.theme.LightColorScheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @After
    fun followThePhoneAgain() = setStyle(AppStyle.PHONE)

    @Test
    fun style_changesTheWindowAtOnce_withoutRecreatingTheActivity() {
        val activity = composeRule.activity

        // One of the two is always the opposite of the phone's mode.
        listOf(AppStyle.LIGHT, AppStyle.DARK, AppStyle.LIGHT).forEach { style ->
            setStyle(style)
            waitForWindow(isDark = style == AppStyle.DARK)
        }

        assertSame(activity, composeRule.activity)
    }

    @Test
    fun configurationChange_keepsTheIconsOfTheChosenStyle() {
        listOf(AppStyle.LIGHT, AppStyle.DARK).forEach { style ->
            setStyle(style)
            waitForWindow(isDark = style == AppStyle.DARK)

            listOf(Configuration.UI_MODE_NIGHT_YES, Configuration.UI_MODE_NIGHT_NO).forEach { mode ->
                composeRule.runOnUiThread {
                    val configuration = Configuration(composeRule.activity.resources.configuration)
                    configuration.uiMode =
                        (configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or mode
                    composeRule.activity.window.decorView.dispatchConfigurationChanged(configuration)
                    composeRule.activity.onConfigurationChanged(configuration)
                }
                waitForWindow(isDark = style == AppStyle.DARK)
            }
        }
    }

    @Test
    fun windowOverTheScreen_hasLightBarIcons_inTheLightStyle() {
        setStyle(AppStyle.LIGHT)
        waitForWindow(isDark = false)

        val activity = composeRule.activity
        composeRule.onNodeWithContentDescription(activity.getString(R.string.more_options))
            .performClick()
        composeRule.onNodeWithText(activity.getString(R.string.label_create)).performClick()

        val root = composeRule.onNode(isDialog()).fetchSemanticsNode().root as ViewRootForTest
        val window = (root.view.parent as DialogWindowProvider).window
        composeRule.runOnIdle {
            assertFalse(window.hasDarkStatusIcons())
            assertFalse(window.hasDarkNavigationIcons())
        }
    }

    private fun setStyle(style: AppStyle) = runBlocking {
        DataStoreSettingsRepository(composeRule.activity.settingsDataStore)
            .updateSettings { copy(style = style) }
    }

    /** Waits because the style is read in the background, and then checks what the user sees. */
    private fun waitForWindow(isDark: Boolean) {
        val window = composeRule.activity.window
        val scheme = if (isDark) DarkColorScheme else LightColorScheme
        composeRule.waitUntil(timeoutMillis = 5_000) {
            (window.decorView.background as? ColorDrawable)?.color == scheme.background.toArgb()
        }
        composeRule.runOnIdle {
            assertEquals(!isDark, window.hasDarkStatusIcons())
        }
    }

    private fun Window.hasDarkStatusIcons() =
        WindowCompat.getInsetsController(this, decorView).isAppearanceLightStatusBars

    private fun Window.hasDarkNavigationIcons() =
        WindowCompat.getInsetsController(this, decorView).isAppearanceLightNavigationBars
}
