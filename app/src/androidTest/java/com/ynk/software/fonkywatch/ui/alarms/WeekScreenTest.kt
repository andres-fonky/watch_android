package com.ynk.software.fonkywatch.ui.alarms

import android.content.res.Configuration
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.Locales
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.filter
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onParent
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.then
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.ynk.software.fonkywatch.R
import com.ynk.software.fonkywatch.data.Alarm
import com.ynk.software.fonkywatch.ui.assertFillColor
import com.ynk.software.fonkywatch.ui.theme.DarkColorScheme
import com.ynk.software.fonkywatch.ui.theme.FonkyWatchTheme
import com.ynk.software.fonkywatch.ui.theme.LightColorScheme
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WeekScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val workAlarm = Alarm(
        id = 1,
        time = LocalTime.of(8, 45),
        days = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY),
        label = "Work",
        isEnabled = true,
    )
    private val sportAlarm = Alarm(
        id = 2,
        time = LocalTime.of(17, 0),
        days = setOf(DayOfWeek.MONDAY),
        label = "Sport",
        isEnabled = false,
    )
    private val fridayAlarm = Alarm(
        id = 3,
        time = LocalTime.of(20, 0),
        days = setOf(DayOfWeek.FRIDAY),
        label = null,
        isEnabled = false,
    )
    private val onceAlarm = Alarm(
        id = 4,
        time = LocalTime.of(22, 45),
        days = emptySet(),
        label = null,
        isEnabled = false,
    )

    @Test
    fun days_areInRowsOfThree_andTheLastOneIsAloneAtTheStart() {
        setScreen(listOf(workAlarm))

        assertRows(
            listOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY),
            listOf(DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY),
            listOf(DayOfWeek.SUNDAY),
        )
    }

    @Test
    fun weekThatStartsOnSunday_hasItInTheFirstCard() {
        setScreen(listOf(workAlarm), firstDay = DayOfWeek.SUNDAY)

        assertRows(
            listOf(DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY),
            listOf(DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY),
            listOf(DayOfWeek.SATURDAY),
        )
    }

    @Test
    fun cardsOfARow_areAsHighAsTheOneWithMostAlarms() {
        setScreen(hourlyAlarms(DayOfWeek.TUESDAY, count = 5) + workAlarm)

        val rows = DayOfWeek.entries.chunked(3).map { row -> row.map { height(card(it.nameRes)) } }
        rows.forEach { row -> row.forEach { assertEquals(row.first(), it, 1f) } }
        assertTrue("$rows", rows[0].first() > rows[1].first())
    }

    @Test
    fun withoutAlarms_theSevenDaysSaySo() {
        setScreen(emptyList())

        DayOfWeek.entries.forEach { day ->
            card(day.nameRes).onChildren()
                .filterToOne(hasText(text(R.string.alarms_empty)))
                .assertIsDisplayed()
        }
        heading(R.string.days_once).assertDoesNotExist()
    }

    @Test
    fun whileLoading_theDaysHaveNoMessage() {
        setScreen(AlarmsUiState(isLoading = true))

        DayOfWeek.entries.forEach { heading(it.nameRes).assertIsDisplayed() }
        composeRule.onAllNodesWithText(text(R.string.alarms_empty)).assertCountEquals(0)
    }

    @Test
    fun alarms_areInEachOfTheirDays_alsoThoseThatTheListHides() {
        val alarms = listOf(workAlarm, sportAlarm)
        setScreen(stateWith(alarms).copy(alarms = emptyList(), selectedLabel = "Gym"))

        assertAlarms(DayOfWeek.MONDAY.nameRes, workAlarm, sportAlarm)
        assertAlarms(DayOfWeek.TUESDAY.nameRes, workAlarm)
        DayOfWeek.entries.drop(2).forEach { assertAlarms(it.nameRes) }
    }

    @Test
    fun switch_hidesAndShowsTheDisabledAlarms_andSaysWhichDaysHaveNoneActive() {
        setScreen(listOf(workAlarm, sportAlarm, fridayAlarm, onceAlarm))
        fun assertMessage(day: DayOfWeek, @StringRes message: Int) {
            card(day.nameRes).onChildren().filterToOne(hasText(text(message))).assertIsDisplayed()
        }
        assertAlarms(R.string.days_once, onceAlarm)
        assertMessage(DayOfWeek.SATURDAY, R.string.alarms_empty)

        disabledSwitch().assertIsOn().performClick().assertIsOff()

        assertAlarms(DayOfWeek.MONDAY.nameRes, workAlarm)
        assertAlarms(DayOfWeek.FRIDAY.nameRes)
        assertMessage(DayOfWeek.FRIDAY, R.string.week_none_active)
        assertMessage(DayOfWeek.SATURDAY, R.string.alarms_empty)
        composeRule.onAllNodesWithText(text(R.string.week_none_active)).assertCountEquals(1)
        heading(R.string.days_once).assertDoesNotExist()

        disabledSwitch().performClick().assertIsOn()

        assertAlarms(DayOfWeek.MONDAY.nameRes, workAlarm, sportAlarm)
        assertAlarms(DayOfWeek.FRIDAY.nameRes, fridayAlarm)
        assertAlarms(R.string.days_once, onceAlarm)
    }

    @Test
    fun onceCard_isTheEighth_onlyWithADisabledOneTimeAlarm() {
        setScreen(listOf(onceAlarm))

        assertAlarms(R.string.days_once, onceAlarm)
        val sunday = bounds(card(DayOfWeek.SUNDAY.nameRes))
        val once = bounds(card(R.string.days_once))
        assertEquals(sunday.top.value, once.top.value, 1f)
        assertTrue(sunday.right < once.left)
    }

    @Test
    fun enabledOneTimeAlarm_staysInItsDayAtMidnight_andGoesToOnceWhenItIsOff() {
        val alarm = onceAlarm.copy(time = LocalTime.of(7, 0), isEnabled = true)
        var state by mutableStateOf(stateWith(listOf(alarm)))
        var now by mutableStateOf(LocalDateTime.of(2026, 1, 11, 23, 59))
        composeRule.setContent { Screen(state, now = now) }
        fun assertOnlyOnMonday() {
            assertAlarms(DayOfWeek.MONDAY.nameRes, alarm)
            DayOfWeek.entries.drop(1).forEach { assertAlarms(it.nameRes) }
            heading(R.string.days_once).assertDoesNotExist()
        }
        assertOnlyOnMonday()

        now = LocalDateTime.of(2026, 1, 12, 0, 0)
        assertOnlyOnMonday()

        now = LocalDateTime.of(2026, 1, 12, 7, 0)
        state = stateWith(listOf(alarm.copy(isEnabled = false)))
        DayOfWeek.entries.forEach { assertAlarms(it.nameRes) }
        assertAlarms(R.string.days_once, alarm)
    }

    @Test
    fun times_followTheFormat() {
        var is24Hour by mutableStateOf(true)
        composeRule.setContent { Screen(stateWith(listOf(fridayAlarm)), is24Hour = is24Hour) }

        assertAlarms(DayOfWeek.FRIDAY.nameRes, fridayAlarm, is24Hour = true)
        is24Hour = false
        assertAlarms(DayOfWeek.FRIDAY.nameRes, fridayAlarm, is24Hour = false)
    }

    @Test
    fun tapOnAnAlarm_reportsIt_alsoIfItIsDisabled() {
        val clicked = mutableListOf<Alarm>()
        setScreen(listOf(workAlarm, sportAlarm), onAlarmClick = { clicked += it })

        alarms(DayOfWeek.TUESDAY.nameRes)[0].performClick()
        alarms(DayOfWeek.MONDAY.nameRes)[1].performClick()

        composeRule.runOnIdle { assertEquals(listOf(workAlarm, sportAlarm), clicked) }
    }

    @Test
    fun largeTextOnASmallPhone_cutsNoTimeNorDay_inBothLanguagesAndFormats() {
        val late = workAlarm.copy(
            id = 5,
            time = LocalTime.of(22, 45),
            days = DayOfWeek.entries.toSet(),
        )
        val alarms = listOf(late, onceAlarm)
        var language by mutableStateOf("es")
        var is24Hour by mutableStateOf(false)
        composeRule.setContent {
            Screen(
                state = stateWith(alarms),
                is24Hour = is24Hour,
                size = DpSize(320.dp, 640.dp),
                fontScale = 2f,
                language = language,
            )
        }

        listOf("es", "en").forEach { newLanguage ->
            listOf(false, true).forEach { newFormat ->
                language = newLanguage
                is24Hour = newFormat
                val time = alarmTimeText(late.time, newFormat, Locale.forLanguageTag(newLanguage))
                val titles = titles(newLanguage)
                titles.forEach { title ->
                    val heading = scrollTo(isHeading() and hasText(title))
                    heading.assertIsWhole()
                    val alarm = heading.onParent().onChildren().filterToOne(hasClickAction())
                    alarm.performScrollTo().assertIsWhollyVisible().assertTextEquals(time)
                    alarm.assertIsWhole()
                }
            }
        }
    }

    @Test
    fun normalPhone_cutsNoTimeOf12Hours_andKeepsThreeColumns() {
        val alarms = listOf(workAlarm.copy(time = LocalTime.of(22, 45)))
        composeRule.setContent { Screen(stateWith(alarms), is24Hour = false, language = "es") }

        val monday = composeRule.onNode(isHeading() and hasText("Lunes")).assertIsWhole()
        val wednesday = composeRule.onNode(isHeading() and hasText("Miércoles")).assertIsWhole()
        assertEquals(bounds(monday).top.value, bounds(wednesday).top.value, 1f)
        monday.onParent().onChildren().filterToOne(hasClickAction()).assertIsWhole()
    }

    @Test
    fun lastOfManyAlarms_canBeReached() {
        val alarms = hourlyAlarms(DayOfWeek.SUNDAY, count = 24)
        setScreen(alarms)

        scrollTo(isHeading() and hasText(text(DayOfWeek.SUNDAY.nameRes)))
        val boxes = alarms(DayOfWeek.SUNDAY.nameRes)
        boxes.assertCountEquals(24)
        boxes[23].performScrollTo().assertIsWhollyVisible()
            .assertTextEquals(timeText(alarms.last()))
    }

    @Test
    fun talkBack_hearsTheDaysAsHeadings_andTheTimeLabelAndStateOfEachAlarm() {
        setScreen(listOf(workAlarm, sportAlarm, fridayAlarm))
        val isDisabled = SemanticsMatcher.expectValue(
            SemanticsProperties.StateDescription,
            text(R.string.week_alarm_disabled),
        )
        val hasNoState = SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription)
        fun description(alarm: Alarm) =
            context.getString(R.string.week_alarm_description, timeText(alarm), alarm.label)

        heading(R.string.week_title).assertIsDisplayed()
        DayOfWeek.entries.forEach { heading(it.nameRes).assertIsDisplayed() }

        alarms(DayOfWeek.MONDAY.nameRes)[0]
            .assertContentDescriptionEquals(description(workAlarm))
            .assert(hasNoState)
        alarms(DayOfWeek.MONDAY.nameRes)[1]
            .assertContentDescriptionEquals(description(sportAlarm))
            .assert(isDisabled)
        // Without a label, its text is enough.
        alarms(DayOfWeek.FRIDAY.nameRes)[0]
            .assertTextEquals(timeText(fridayAlarm))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription))
            .assert(isDisabled)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assert(
                SemanticsMatcher("says that a tap edits it") {
                    it.config[SemanticsActions.OnClick].label == text(R.string.alarm_edit_title)
                },
            )
    }

    @Test
    fun topIcons_haveADescription_andReturnToTheList() {
        var returns = 0
        composeRule.setContent {
            Screen(stateWith(emptyList()), onShowList = { returns++ })
        }

        composeRule.onNodeWithContentDescription(text(R.string.more_options)).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(text(R.string.week_open)).assertDoesNotExist()
        composeRule.onNodeWithContentDescription(text(R.string.week_close)).performClick()

        composeRule.runOnIdle { assertEquals(1, returns) }
    }

    @Test
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.O)
    fun disabledAlarms_areGrey_inBothStyles() {
        var isDark by mutableStateOf(false)
        composeRule.setContent {
            Screen(stateWith(listOf(workAlarm, sportAlarm)), isDark = isDark)
        }

        listOf(LightColorScheme, DarkColorScheme).forEach { scheme ->
            isDark = scheme == DarkColorScheme
            alarms(DayOfWeek.MONDAY.nameRes)[0].assertFillColor(scheme.surface)
            alarms(DayOfWeek.MONDAY.nameRes)[1].assertFillColor(scheme.outlineVariant)
        }
    }

    /** One alarm for each hour of [day], from midnight on. */
    private fun hourlyAlarms(day: DayOfWeek, count: Int) = List(count) { hour ->
        workAlarm.copy(id = 100L + hour, time = LocalTime.of(hour, 0), days = setOf(day))
    }

    private fun setScreen(
        alarms: List<Alarm>,
        firstDay: DayOfWeek = DayOfWeek.MONDAY,
        onAlarmClick: (Alarm) -> Unit = {},
    ) = setScreen(stateWith(alarms), firstDay, onAlarmClick)

    private fun setScreen(
        state: AlarmsUiState,
        firstDay: DayOfWeek = DayOfWeek.MONDAY,
        onAlarmClick: (Alarm) -> Unit = {},
    ) = composeRule.setContent {
        Screen(state, firstDay = firstDay, onAlarmClick = onAlarmClick)
    }

    /** The week on a phone of this [size], with a switch that works. */
    @Composable
    private fun Screen(
        state: AlarmsUiState,
        is24Hour: Boolean = true,
        now: LocalDateTime = LocalDateTime.of(2026, 1, 7, 12, 0),
        firstDay: DayOfWeek = DayOfWeek.MONDAY,
        size: DpSize = DpSize(360.dp, 780.dp),
        fontScale: Float = 1f,
        language: String? = null,
        isDark: Boolean = false,
        onAlarmClick: (Alarm) -> Unit = {},
        onShowList: () -> Unit = {},
    ) {
        val phone = DeviceConfigurationOverride.ForcedSize(size) then
            DeviceConfigurationOverride.FontScale(fontScale) then
            DeviceConfigurationOverride.Locales(
                LocaleList(language ?: context.resources.configuration.locales[0].toLanguageTag()),
            )
        DeviceConfigurationOverride(phone) {
            var showDisabled by remember { mutableStateOf(true) }
            CompositionLocalProvider(LocalFirstDayOfWeek provides firstDay) {
                FonkyWatchTheme(isDark = isDark) {
                    WeekScreen(
                        uiState = state,
                        is24Hour = is24Hour,
                        now = now,
                        showDisabled = showDisabled,
                        onShowDisabledChange = { showDisabled = it },
                        onAlarmClick = onAlarmClick,
                        onShowList = onShowList,
                        onEditLabels = {},
                        onOpenSettings = {},
                    )
                }
            }
        }
    }

    private fun stateWith(alarms: List<Alarm>) = AlarmsUiState(
        alarms = alarms,
        allAlarms = alarms,
        hasAlarms = alarms.isNotEmpty(),
        isLoading = false,
    )

    /** Checks that the cards of the days are in these rows, one column under another. */
    private fun assertRows(vararg rows: List<DayOfWeek>) {
        val cards = rows.map { row -> row.map { bounds(card(it.nameRes)) } }
        cards.forEach { row ->
            row.forEachIndexed { column, card ->
                assertEquals(row.first().top.value, card.top.value, 1f)
                assertEquals(cards.first()[column].left.value, card.left.value, 1f)
                assertEquals(cards.first()[column].right.value, card.right.value, 1f)
            }
            row.zipWithNext { left, right -> assertTrue(left.right < right.left) }
        }
        cards.zipWithNext { above, below ->
            assertTrue(above.first().bottom < below.first().top)
        }
    }

    /** Checks the alarms of a card, through their times, in order. */
    private fun assertAlarms(
        @StringRes title: Int,
        vararg expected: Alarm,
        is24Hour: Boolean = true,
    ) {
        val boxes = alarms(title)
        boxes.assertCountEquals(expected.size)
        expected.forEachIndexed { index, alarm ->
            boxes[index].assertTextEquals(timeText(alarm, is24Hour))
        }
    }

    /** Fails if the text of the node is cut or takes more than a line. */
    private fun SemanticsNodeInteraction.assertIsWhole(): SemanticsNodeInteraction {
        val layouts = mutableListOf<TextLayoutResult>()
        performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        val text = layout.layoutInput.text
        assertEquals("Lines of $text", 1, layout.lineCount)
        // Not hasVisualOverflow, which is also true for a text that fits but may not wrap.
        val right = layout.getLineRight(0)
        assertTrue("$text needs $right of ${layout.size.width}", right <= layout.size.width)
        return this
    }

    private fun titles(language: String): List<String> {
        val configuration = Configuration(context.resources.configuration)
        configuration.setLocale(Locale.forLanguageTag(language))
        val localized = context.createConfigurationContext(configuration)
        return (DayOfWeek.entries.map { it.nameRes } + R.string.days_once).map(localized::getString)
    }

    private fun scrollTo(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(matcher)
        return composeRule.onNode(matcher)
    }

    private fun heading(@StringRes title: Int) =
        composeRule.onNode(isHeading() and hasText(text(title)))

    private fun card(@StringRes title: Int) = heading(title).onParent()

    private fun alarms(@StringRes title: Int) =
        card(title).onChildren().filter(hasClickAction())

    private fun disabledSwitch() =
        composeRule.onNode(isToggleable() and hasText(text(R.string.week_show_disabled)))

    private fun bounds(node: SemanticsNodeInteraction): DpRect = node.getUnclippedBoundsInRoot()

    private fun height(node: SemanticsNodeInteraction): Float =
        bounds(node).run { bottom - top }.value

    private fun timeText(alarm: Alarm, is24Hour: Boolean = true): String =
        alarmTimeText(alarm.time, is24Hour, context.resources.configuration.locales[0])

    private fun text(@StringRes id: Int): String = context.getString(id)
}
