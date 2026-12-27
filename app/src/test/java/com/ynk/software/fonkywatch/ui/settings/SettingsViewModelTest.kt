package com.ynk.software.fonkywatch.ui.settings

import com.ynk.software.fonkywatch.data.AlarmSound
import com.ynk.software.fonkywatch.data.AlarmSoundRepository
import com.ynk.software.fonkywatch.data.AlarmVolume
import com.ynk.software.fonkywatch.data.AlarmVolumeRepository
import com.ynk.software.fonkywatch.data.AppSettings
import com.ynk.software.fonkywatch.data.AppStyle
import com.ynk.software.fonkywatch.data.LanguageRepository
import com.ynk.software.fonkywatch.data.SettingsRepository
import com.ynk.software.fonkywatch.data.StartScreen
import com.ynk.software.fonkywatch.data.UpcomingNotice
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class SettingsViewModelTest {

    private val settings = FakeSettingsRepository()
    private val languages = FakeLanguageRepository()
    private val volume = FakeVolumeRepository()
    private val appliedNotices = mutableListOf<UpcomingNotice>()

    @Before
    fun setMainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun resetMainDispatcher() = Dispatchers.resetMain()

    @Test
    fun state_startsWithWhatIsStored() = runTest {
        settings.stored.value = AppSettings(style = AppStyle.DARK)
        languages.current = "es"
        val viewModel = viewModel()
        assertTrue(viewModel.uiState.value.isLoading)

        collect(viewModel)

        assertEquals(
            SettingsUiState(
                settings = AppSettings(style = AppStyle.DARK),
                language = "es",
                alarmVolume = AlarmVolume(level = 4, range = 1..7),
                isLoading = false,
            ),
            viewModel.uiState.value,
        )
    }

    @Test
    fun eachChange_isStoredAndShown() = runTest {
        val viewModel = viewModel().also { collect(it) }

        viewModel.updateSettings { copy(style = AppStyle.LIGHT) }
        viewModel.updateSettings { copy(startScreen = StartScreen.CLOCK) }
        viewModel.setAlarmVolume(6)

        val expected = AppSettings(style = AppStyle.LIGHT, startScreen = StartScreen.CLOCK)
        assertEquals(expected, settings.stored.value)
        assertEquals(expected, viewModel.uiState.value.settings)
        assertEquals(6, viewModel.uiState.value.alarmVolume.level)
    }

    @Test
    fun language_canBeChosen_andFollowThePhoneAgain() = runTest {
        val viewModel = viewModel().also { collect(it) }

        listOf("es", "en", null).forEach { language ->
            viewModel.setLanguage(language)
            assertEquals(language, languages.current)
            assertEquals(language, viewModel.uiState.value.language)
        }
    }

    @Test
    fun whenSettingsCannotBeStored_theOldOnesStay() = runTest {
        settings.error = IOException()
        val viewModel = viewModel().also { collect(it) }

        viewModel.updateSettings { copy(style = AppStyle.LIGHT) }

        assertEquals(AppSettings(), viewModel.uiState.value.settings)
    }

    @Test
    fun aNewNotice_isApplied_onceItIsStored() = runTest {
        val viewModel = viewModel()

        viewModel.setUpcomingNotice(UpcomingNotice.ONE_HOUR)
        assertEquals(listOf(UpcomingNotice.ONE_HOUR), appliedNotices)

        settings.error = IOException()
        viewModel.setUpcomingNotice(UpcomingNotice.NONE)
        assertEquals(listOf(UpcomingNotice.ONE_HOUR), appliedNotices)
    }

    private fun viewModel() = SettingsViewModel(
        settingsRepository = settings,
        languageRepository = languages,
        volumeRepository = volume,
        applyNotice = {
            assertEquals(it, settings.stored.value.upcomingNotice)
            appliedNotices += it
        },
        soundRepository = NoSounds,
    )

    private fun TestScope.collect(viewModel: SettingsViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
    }

    private class FakeSettingsRepository : SettingsRepository {
        val stored = MutableStateFlow(AppSettings())
        var error: IOException? = null

        override fun getSettingsStream(): Flow<AppSettings> = stored

        override suspend fun updateSettings(change: AppSettings.() -> AppSettings) {
            error?.let { throw it }
            stored.update(change)
        }
    }

    private class FakeLanguageRepository : LanguageRepository {
        var current: String? = null

        override fun getLanguage(): String? = current

        override fun setLanguage(language: String?) {
            current = language
        }
    }

    private class FakeVolumeRepository : AlarmVolumeRepository {
        private val volume = MutableStateFlow(AlarmVolume(level = 4, range = 1..7))

        override fun getVolumeStream(): Flow<AlarmVolume> = volume

        override fun setLevel(level: Int) = volume.update { it.copy(level = level) }
    }

    private object NoSounds : AlarmSoundRepository {
        override suspend fun getSounds(): List<AlarmSound.Custom> = emptyList()
        override suspend fun addSound(source: String): AlarmSound.Custom? = null
    }
}
