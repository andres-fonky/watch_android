package com.ynk.software.fonkywatch.ui

import com.ynk.software.fonkywatch.data.AppStyle
import com.ynk.software.fonkywatch.data.StyleRepository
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
    fun style_isNullUntilItIsRead_andThenFollowsEveryChange() = runTest {
        val styles = MutableSharedFlow<AppStyle>()
        val viewModel = collectedViewModel(styles)
        assertNull(viewModel.style.value)

        AppStyle.entries.forEach { style ->
            styles.emit(style)
            assertEquals(style, viewModel.style.value)
        }
    }

    /** The stream ends after a reading error. */
    @Test
    fun style_staysWhenTheStreamEnds() = runTest {
        val viewModel = collectedViewModel(flowOf(AppStyle.PHONE))

        assertEquals(AppStyle.PHONE, viewModel.style.value)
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

    private fun TestScope.collectedViewModel(styles: Flow<AppStyle>): AppViewModel {
        val viewModel = AppViewModel(FakeStyleRepository(styles))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.style.collect {} }
        return viewModel
    }

    private class FakeStyleRepository(private val styles: Flow<AppStyle>) : StyleRepository {

        override fun getStyleStream(): Flow<AppStyle> = styles

        override suspend fun setStyle(style: AppStyle) = error("Not used")
    }
}
