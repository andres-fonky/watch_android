package com.ynk.software.fonkywatch.ui

import com.ynk.software.fonkywatch.data.AppSettings
import com.ynk.software.fonkywatch.data.AppStyle
import com.ynk.software.fonkywatch.data.SettingsRepository
import com.ynk.software.fonkywatch.data.StartScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModelTest {

    @Before
    fun setMainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun resetMainDispatcher() = Dispatchers.resetMain()

    @Test
    fun settings_areNullUntilTheyAreRead_andThenFollowEveryChange() = runTest {
        val settings = MutableSharedFlow<AppSettings>()
        val viewModel = collectedViewModel(settings)
        assertNull(viewModel.settings.value)

        AppStyle.entries.forEach { style ->
            settings.emit(AppSettings(style = style))
            assertEquals(AppSettings(style = style), viewModel.settings.value)
        }
    }

    /** The stream ends after a reading error. */
    @Test
    fun settings_stayWhenTheStreamEnds() = runTest {
        val viewModel = collectedViewModel(flowOf(AppSettings()))

        assertEquals(AppSettings(), viewModel.settings.value)
    }

    @Test
    fun onlyThePhoneStyle_dependsOnThePhone() {
        assertTrue(AppStyle.PHONE.isDark(isPhoneDark = true))
        assertFalse(AppStyle.PHONE.isDark(isPhoneDark = false))
        listOf(true, false).forEach { isPhoneDark ->
            assertFalse(AppStyle.LIGHT.isDark(isPhoneDark))
            assertTrue(AppStyle.DARK.isDark(isPhoneDark))
        }
    }

    @Test
    fun eachStartScreen_hasItsOwnDestination() {
        assertEquals(AppDestination.entries, StartScreen.entries.map { it.destination })
    }

    private fun TestScope.collectedViewModel(settings: Flow<AppSettings>): AppViewModel {
        val viewModel = AppViewModel(FakeSettingsRepository(settings))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.settings.collect {} }
        return viewModel
    }

    private class FakeSettingsRepository(private val settings: Flow<AppSettings>) : SettingsRepository {

        override fun getSettingsStream(): Flow<AppSettings> = settings

        override suspend fun updateSettings(change: AppSettings.() -> AppSettings) = error("Not used")
    }
}
