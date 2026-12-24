package com.ynk.software.fonkywatch.ui.stopwatch

import com.ynk.software.fonkywatch.data.Stopwatch
import com.ynk.software.fonkywatch.data.StopwatchRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StopwatchViewModelTest {

    private var now = 1_000L
    private val repository = FakeStopwatchRepository()

    /** It does not run the changes at once, as when the phone is busy. */
    @Before
    fun setMainDispatcher() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun resetMainDispatcher() = Dispatchers.resetMain()

    @Test
    fun uiState_isLoadingUntilTheStopwatchIsRead() = runTest {
        val viewModel = viewModel()
        runCurrent()
        assertEquals(StopwatchUiState(Stopwatch(), isLoading = true), viewModel.uiState.value)

        repository.isRead.complete(Unit)
        runCurrent()

        assertEquals(StopwatchUiState(Stopwatch(), isLoading = false), viewModel.uiState.value)
    }

    @Test
    fun eachAction_usesTheTimeOfTheTap() = runTest {
        val viewModel = viewModel()
        repository.isRead.complete(Unit)

        tap { viewModel.start() }
        assertEquals(Stopwatch(runningSince = 1_000), viewModel.uiState.value.stopwatch)

        now = 3_000
        tap { viewModel.addLap() }
        now = 4_000
        tap { viewModel.pause() }
        val paused = Stopwatch(accumulated = 3_000, lapTotals = listOf(2_000))
        assertEquals(paused, viewModel.uiState.value.stopwatch)

        tap { viewModel.reset() }
        assertEquals(Stopwatch(), viewModel.uiState.value.stopwatch)
    }

    private fun TestScope.viewModel(): StopwatchViewModel {
        val viewModel = StopwatchViewModel(repository, getNow = { now })
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        return viewModel
    }

    /** The change arrives late to the repository, half a second after the tap. */
    private fun TestScope.tap(action: () -> Unit) {
        action()
        now += 500
        runCurrent()
    }

    private class FakeStopwatchRepository : StopwatchRepository {

        val isRead = CompletableDeferred<Unit>()
        private val stopwatch = MutableStateFlow(Stopwatch())

        override fun getStopwatchStream(): Flow<Stopwatch> = flow {
            isRead.await()
            emitAll(stopwatch)
        }

        override suspend fun start(at: Long) = stopwatch.update { it.started(at) }

        override suspend fun pause(at: Long) = stopwatch.update { it.paused(at) }

        override suspend fun addLap(at: Long) = stopwatch.update { it.withLap(at) }

        override suspend fun reset() = stopwatch.update { it.reset() }
    }
}
