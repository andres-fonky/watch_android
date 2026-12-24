package com.ynk.software.fonkywatch.ui.alarms

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.provider.Settings
import java.util.Locale
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32])
class PhoneTimeFormatTest {

    private val context: Application = RuntimeEnvironment.getApplication()

    @Test
    @Config(qualifiers = "es-rES")
    fun spanishPhone_withTheAppInEnglish_has24Hours() {
        assertTrue(isPhone24Hour(appIn("en-US")))
    }

    @Test
    @Config(qualifiers = "en-rUS")
    fun americanPhone_withTheAppInSpanish_has12Hours() {
        assertFalse(isPhone24Hour(appIn("es-ES")))
    }

    @Test
    @Config(qualifiers = "en-rUS")
    fun theFormatChosenInThePhone_winsOverItsLanguage() {
        Settings.System.putString(context.contentResolver, Settings.System.TIME_12_24, "24")

        assertTrue(isPhone24Hour(appIn("en-US")))
    }

    private fun appIn(language: String): Context = context.createConfigurationContext(
        Configuration(context.resources.configuration).apply {
            setLocale(Locale.forLanguageTag(language))
        },
    )
}
