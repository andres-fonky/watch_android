package com.ynk.software.fonkywatch.data

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

/** The languages the app is translated to, the same ones as `localeFilters` in build.gradle.kts. */
val APP_LANGUAGES = listOf("en", "es")

interface LanguageRepository {

    /** The language chosen in the app, or null if it follows the phone. */
    fun getLanguage(): String?

    /** Changes the language of the app, or follows the phone if it is null. Recreates the activity. */
    fun setLanguage(language: String?)
}

/**
 * Android stores the language from version 13 on, and AppCompat does below it. Both work only while
 * an `AppCompatActivity` exists. Call it on the main thread.
 */
class AppCompatLanguageRepository : LanguageRepository {

    override fun getLanguage(): String? = AppCompatDelegate.getApplicationLocales()[0]?.language

    override fun setLanguage(language: String?) = AppCompatDelegate.setApplicationLocales(
        if (language == null) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(language)
        },
    )
}
