package com.ynk.software.fonkywatch.ui.alarms

import com.ynk.software.fonkywatch.data.AlarmSound
import com.ynk.software.fonkywatch.data.LabelChanges
import com.ynk.software.fonkywatch.data.LabelColor
import com.ynk.software.fonkywatch.data.LabelGroup
import java.time.DayOfWeek
import java.util.Locale
import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LabelGroupsTest {

    private val english = Locale.forLanguageTag("en-US")
    private val spanish = Locale.forLanguageTag("es-ES")

    @Test
    fun eachLabel_isOnce_inItsGroupOrAmongTheUngrouped() {
        val grouped = groupLabels(
            labels = listOf("Work", "Run", "Trash", "Gym", "Pills", "Weekend"),
            labelGroups = mapOf(
                "Run" to "Sport",
                "Gym" to "Sport",
                "Trash" to "Home",
                "Pills" to "Home",
            ),
            locale = english,
        )

        assertEquals(
            GroupedLabels(
                groups = listOf(
                    GroupOfLabels("Home", listOf("Pills", "Trash")),
                    GroupOfLabels("Sport", listOf("Gym", "Run")),
                ),
                ungrouped = listOf("Weekend", "Work"),
            ),
            grouped,
        )
    }

    @Test
    fun withoutGroups_allTheLabelsAreUngrouped_andWithoutLabelsThereIsNothing() {
        assertEquals(
            GroupedLabels(groups = emptyList(), ungrouped = listOf("A", "B")),
            groupLabels(listOf("B", "A"), emptyMap(), english),
        )
        // A group without labels does not exist, not even if something still names it.
        assertEquals(
            GroupedLabels(groups = emptyList(), ungrouped = emptyList()),
            groupLabels(emptyList(), mapOf("Gone" to "Home"), english),
        )
    }

    @Test
    fun allLabelsInGroups_leaveNoneUngrouped() {
        assertEquals(
            GroupedLabels(listOf(GroupOfLabels("Home", listOf("A"))), ungrouped = emptyList()),
            groupLabels(listOf("A"), mapOf("A" to "Home"), english),
        )
    }

    @Test
    fun order_isTheAlphabeticalOneOfTheLanguage_ignoringCaseAndAccents() {
        val expected = listOf("árbol", "Avión", "nube", "ñu", "oso", "Zorro")
        assertOrder(expected, spanish)
        assertOrder(listOf("alarm", "Bus", "école", "Eel", "zoo"), english)
    }

    @Test
    fun enye_isAfterAllTheNs_onlyInSpanish() {
        assertOrder(listOf("nube", "nz", "ña"), spanish)
        assertOrder(listOf("ña", "nube", "nz"), english)
    }

    @Test
    fun namesThatOnlyDifferInAccentsOrCase_haveAFixedOrder() {
        listOf(english, spanish).forEach { locale ->
            assertOrder(listOf("casa", "Casa", "cása"), locale)
        }
    }

    @Test
    fun namesThatTheLanguageDoesNotTellApart_areBothKept_inAFixedOrder() {
        // The Java rules ignore control characters, so for them these are the same name.
        val names = listOf("Home", "Home\u0001")
        assertOrder(names, english)

        val grouped = groupLabels(
            labels = listOf("A", "B"),
            labelGroups = mapOf("A" to names[1], "B" to names[0]),
            locale = english,
        )
        assertEquals(
            listOf(GroupOfLabels(names[0], listOf("B")), GroupOfLabels(names[1], listOf("A"))),
            grouped.groups,
        )
    }

    @Test
    fun groupAlarmsWithout_countsOnlyTheOtherLabels_ofEveryGroupInOrder() {
        val state = AlarmsUiState(
            labels = listOf("Run", "Gym", "Swim", "Pills", "Trash", "Alone", "Free"),
            labelGroups = mapOf(
                "Run" to "Sport",
                "Gym" to "Sport",
                "Swim" to "Sport",
                "Pills" to "Home",
                "Trash" to "Home",
                "Alone" to "Alone",
            ),
            alarmCounts = mapOf("Run" to 4, "Gym" to 2, "Pills" to 1, "Trash" to 2, "Alone" to 1),
            labelAlarms = mapOf(
                "Run" to sharing(false),
                "Gym" to sharing(true),
                "Pills" to sharing(true),
                "Trash" to sharing(false),
                "Alone" to sharing(true),
            ),
        )

        val alarms = state.groupAlarmsWithout("Run", english)

        assertEquals(
            mapOf(
                "Alone" to GroupAlarms(count = 1, isEnabled = true),
                // One label is on and the other one is off.
                "Home" to GroupAlarms(count = 3, isEnabled = null),
                // "Swim" has no alarms, so it does not make them mixed.
                "Sport" to GroupAlarms(count = 2, isEnabled = true),
            ),
            alarms,
        )
        assertEquals(listOf("Alone", "Home", "Sport"), alarms.keys.toList())
        // The group of the only label in it is still offered.
        assertEquals(
            GroupAlarms(count = 0, isEnabled = null),
            state.groupAlarmsWithout("Alone", english)["Alone"],
        )
    }

    @Test
    fun groupAlarmsWithout_aLabelWithMixedAlarms_isMixed() {
        val state = AlarmsUiState(
            labels = listOf("Run", "Gym"),
            labelGroups = mapOf("Run" to "Sport", "Gym" to "Sport"),
            alarmCounts = mapOf("Gym" to 2),
            labelAlarms = mapOf("Gym" to sharing(null)),
        )

        assertEquals(
            mapOf("Sport" to GroupAlarms(count = 2, isEnabled = null)),
            state.groupAlarmsWithout("Run", english),
        )
    }

    @Test
    fun groupAlarmsAfter_withoutChanges_addsTheAlarmsOfTheLabel() {
        val none = LabelChanges()
        val on = GroupAlarms(count = 2, isEnabled = true)
        assertEquals(GroupAlarms(3, true), groupAlarmsAfter(none, on, 1, sharing(true)))
        assertEquals(GroupAlarms(3, null), groupAlarmsAfter(none, on, 1, sharing(false)))
        assertEquals(GroupAlarms(3, null), groupAlarmsAfter(none, on, 1, sharing(null)))
        assertEquals(
            GroupAlarms(3, null),
            groupAlarmsAfter(none, on.copy(isEnabled = null), 1, sharing(true)),
        )
    }

    @Test
    fun groupAlarmsAfter_labelWithoutAlarms_leavesOnlyTheOnesOfTheGroup() {
        val off = GroupAlarms(count = 2, isEnabled = false)
        assertEquals(off, groupAlarmsAfter(LabelChanges(), off, 0, null))
    }

    @Test
    fun groupAlarmsAfter_newGroup_hasOnlyTheAlarmsOfTheLabel() {
        val none = LabelChanges()
        assertEquals(GroupAlarms(2, false), groupAlarmsAfter(none, null, 2, sharing(false)))
        assertEquals(GroupAlarms(0, null), groupAlarmsAfter(none, null, 0, null))
        // Nothing to turn on, whatever the switch says.
        val changes = LabelChanges(isEnabled = true, isGroupEnabled = true)
        assertEquals(GroupAlarms(0, null), groupAlarmsAfter(changes, null, 0, null))
    }

    @Test
    fun groupAlarmsAfter_changes_eachSwitchCountsForItsOwnAlarms() {
        val others = GroupAlarms(count = 2, isEnabled = true)
        val own = sharing(true)
        val off = LabelChanges(isEnabled = false)
        assertEquals(GroupAlarms(3, null), groupAlarmsAfter(off, others, 1, own))
        val allOff = LabelChanges(isEnabled = false, isGroupEnabled = false)
        assertEquals(GroupAlarms(3, false), groupAlarmsAfter(allOff, others, 1, own))
    }

    @Test
    fun toggleGroupEnabled_movesBothSwitches_andMixedOnesGoOffFirst() {
        val changes = LabelChanges(days = setOf(DayOfWeek.MONDAY))
        val others = GroupAlarms(count = 2, isEnabled = true)

        val off = changes.toggleGroupEnabled(others, 1, sharing(false))
        assertEquals(changes.copy(isEnabled = false, isGroupEnabled = false), off)

        val on = off.toggleGroupEnabled(others, 1, sharing(false))
        assertEquals(changes.copy(isEnabled = true, isGroupEnabled = true), on)

        // Turning off only the label makes them mixed again.
        val mixed = on.copy(isEnabled = false)
        assertEquals(off, mixed.toggleGroupEnabled(others, 1, sharing(false)))
    }

    @Test
    fun toggleGroupEnabled_turnsOnAlarmsThatAreAllOff() {
        assertEquals(
            LabelChanges(isEnabled = true, isGroupEnabled = true),
            LabelChanges().toggleGroupEnabled(GroupAlarms(1, false), 1, sharing(false)),
        )
    }

    @Test
    fun withGroupText_anotherGroup_forgetsOnlyTheSwitchOfTheGroup() {
        val changes = LabelChanges(
            isEnabled = false,
            color = LabelColor(1),
            group = LabelGroup("Home"),
            isGroupEnabled = false,
        )
        listOf("Home" to "Homes", "Home" to "", "" to "Home", "musica" to "música")
            .forEach { (old, new) ->
                assertEquals(
                    "$old to $new",
                    changes.copy(isGroupEnabled = null),
                    changes.withGroupText(old, new),
                )
            }
    }

    @Test
    fun withGroupText_onlyCaseOrSpaces_keepsTheChanges() {
        val changes = LabelChanges(isEnabled = false, isGroupEnabled = false)
        listOf("Home" to "hOME", "Home" to " Home ", "My home" to "My   home", "" to "  ")
            .forEach { (old, new) ->
                assertEquals("$old to $new", changes, changes.withGroupText(old, new))
            }
    }

    @Test
    fun groupChange_isNullForTheStoredGroup_alsoInAnotherCaseOrWithSpaces() {
        assertNull(groupChange(stored = "Home", text = "Home"))
        assertNull(groupChange(stored = "Home", text = "  hOME "))
        assertNull(groupChange(stored = null, text = ""))
        assertNull(groupChange(stored = null, text = "   "))
    }

    @Test
    fun groupChange_hasTheCleanName_orNoneForABlankText() {
        assertEquals(LabelGroup("My home"), groupChange(stored = null, text = " My  home "))
        assertEquals(LabelGroup("Sport"), groupChange(stored = "Home", text = "Sport"))
        assertEquals(LabelGroup(null), groupChange(stored = "Home", text = "  "))
        assertEquals(LabelGroup(null), groupChange(stored = "Home", text = ""))
    }

    /** Checks the order of [expected] as labels and as groups, whatever the order they come in. */
    private fun assertOrder(expected: List<String>, locale: Locale) {
        listOf(expected, expected.reversed(), expected.shuffled(Random(1))).forEach {
            assertEquals(expected, groupLabels(it, emptyMap(), locale).ungrouped)
            // The labels are numbers, so that only the groups are under test.
            val labels = it.indices.map(Int::toString)
            val groups = groupLabels(labels, labels.zip(it).toMap(), locale).groups
            assertEquals(expected, groups.map(GroupOfLabels::name))
        }
    }

    private fun sharing(isEnabled: Boolean?) =
        LabelAlarms(isEnabled, days = emptySet(), sound = AlarmSound.PhoneDefault)
}
