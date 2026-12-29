package com.ynk.software.fonkywatch

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.annotation.PluralsRes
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

    @Test
    fun labelTexts_areInTheLanguageOfThePhone() {
        val spanishTexts = listOf(
            "Editar etiquetas",
            "Editar etiqueta",
            "Eliminar",
            "Atrás",
            "¿Eliminar «Gym»?",
            "Ninguna alarma usa esta etiqueta.",
            "0 alarmas",
            "1 alarma",
            "2 alarmas",
            "1 alarma se quedará sin etiqueta.",
            "2 alarmas se quedarán sin etiqueta.",
        )
        assertEquals(spanishTexts, labelTexts("es-ES"))
        assertEquals(spanishTexts, labelTexts("es-MX"))
        assertEquals(
            listOf(
                "Edit labels",
                "Edit label",
                "Delete",
                "Back",
                "Delete “Gym”?",
                "No alarm uses this label.",
                "0 alarms",
                "1 alarm",
                "2 alarms",
                "1 alarm will be left without a label.",
                "2 alarms will be left without a label.",
            ),
            labelTexts("en-US"),
        )
    }

    @Test
    fun groupTexts_areInTheLanguageOfThePhone() {
        val spanishTexts = listOf(
            "Grupo Casa: Medicinas",
            "Grupo",
            "Nombre del grupo",
            "Sin grupo",
            "Alarmas de este grupo",
            "Desplegado",
            "Oculto",
            "Mostrar todos los grupos",
            "Mostrar menos grupos",
        )
        assertEquals(spanishTexts, groupTexts("es-ES"))
        assertEquals(spanishTexts, groupTexts("es-MX"))
        assertEquals(
            listOf(
                "Group Casa: Medicinas",
                "Group",
                "Group name",
                "No group",
                "Alarms in this group",
                "Expanded",
                "Hidden",
                "Show all groups",
                "Show fewer groups",
            ),
            groupTexts("en-US"),
        )
    }

    private fun groupTexts(languages: String): List<String> {
        val localized = localizedContext(languages)
        return listOf(
            localized.getString(R.string.alarms_group_description, "Casa", "Medicinas"),
            localized.getString(R.string.label_group),
            localized.getString(R.string.label_group_name),
            localized.getString(R.string.label_group_none),
            localized.getString(R.string.label_group_alarms_title),
            localized.getString(R.string.label_group_expanded),
            localized.getString(R.string.label_group_collapsed),
            localized.getString(R.string.label_groups_show_all),
            localized.getString(R.string.label_groups_show_fewer),
        )
    }

    @Test
    fun deletedAlarmTexts_areInTheLanguageOfThePhone() {
        assertEquals(listOf("Alarma eliminada", "Deshacer"), deletedAlarmTexts("es-ES"))
        assertEquals(listOf("Alarm deleted", "Undo"), deletedAlarmTexts("en-US"))
    }

    private fun deletedAlarmTexts(languages: String): List<String> =
        listOf(R.string.alarm_deleted, R.string.action_undo)
            .map(localizedContext(languages)::getString)

    @Test
    fun weekTexts_areInTheLanguageOfThePhone() {
        assertEquals(
            listOf(
                "Semana",
                "Ver semana",
                "Ver lista",
                "Mostrar desactivadas",
                "Ninguna activa",
                "Desactivada",
                "Una vez",
            ),
            weekTexts("es-ES"),
        )
        assertEquals(
            listOf(
                "Week",
                "Show week",
                "Show list",
                "Show disabled",
                "None active",
                "Disabled",
                "Once",
            ),
            weekTexts("en-US"),
        )
    }

    private fun weekTexts(languages: String): List<String> = listOf(
        R.string.week_title,
        R.string.week_open,
        R.string.week_close,
        R.string.week_show_disabled,
        R.string.week_none_active,
        R.string.week_alarm_disabled,
        R.string.days_once,
    ).map(localizedContext(languages)::getString)

    private fun labelTexts(languages: String): List<String> {
        val localized = localizedContext(languages)
        fun quantity(@PluralsRes id: Int, count: Int) =
            localized.resources.getQuantityString(id, count, count)
        return listOf(
            localized.getString(R.string.labels_edit),
            localized.getString(R.string.label_edit_title),
            localized.getString(R.string.action_delete),
            localized.getString(R.string.action_back),
            localized.getString(R.string.label_delete_title, "Gym"),
            localized.getString(R.string.label_delete_unused),
            quantity(R.plurals.label_alarm_count, 0),
            quantity(R.plurals.label_alarm_count, 1),
            quantity(R.plurals.label_alarm_count, 2),
            quantity(R.plurals.label_delete_alarms, 1),
            quantity(R.plurals.label_delete_alarms, 2),
        )
    }

    private fun menuTitles(languages: String): List<String> = listOf(
        R.string.alarms_title,
        R.string.stopwatch_title,
        R.string.timer_title,
        R.string.clock_title,
    ).map(localizedContext(languages)::getString)

    /** The app on a phone set to [languages], in order of preference. */
    private fun localizedContext(languages: String): Context {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val configuration = Configuration(context.resources.configuration)
        configuration.setLocales(LocaleList.forLanguageTags(languages))
        return context.createConfigurationContext(configuration)
    }
}
