package com.ynk.software.fonkywatch

import android.content.res.Configuration
import android.os.LocaleList
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LanguagesTest {

    private val english = listOf("Alarms", "Stopwatch", "Timer", "Clock")
    private val spanish = listOf("Alarmas", "Cronómetro", "Temporizador", "Reloj")

    @Test
    fun spanishPhone_showsSpanish() {
        assertEquals(spanish, menuTitles("es-ES"))
        assertEquals(spanish, menuTitles("es-MX"))
    }

    @Test
    fun englishPhone_showsEnglish() {
        assertEquals(english, menuTitles("en-US"))
    }

    @Test
    fun unsupportedLanguage_fallsBackToEnglish() {
        assertEquals(english, menuTitles("fr-FR"))
    }

    @Test
    fun unsupportedFirstLanguage_usesTheNextSupportedOne() {
        assertEquals(spanish, menuTitles("fr-FR,es-ES"))
    }

    /** The menu titles on a phone set to [languages], in order of preference. */
    private fun menuTitles(languages: String): List<String> {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val configuration = Configuration(context.resources.configuration)
        configuration.setLocales(LocaleList.forLanguageTags(languages))
        val localized = context.createConfigurationContext(configuration)
        return listOf(
            R.string.alarms_title,
            R.string.stopwatch_title,
            R.string.timer_title,
            R.string.clock_title,
        ).map(localized::getString)
    }
}
