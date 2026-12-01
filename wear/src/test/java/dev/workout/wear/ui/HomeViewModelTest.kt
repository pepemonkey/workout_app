package dev.workout.wear.ui

import app.cash.turbine.test
import dev.workout.wear.protocol.WatchCommand
import dev.workout.wear.protocol.WatchRoutine
import dev.workout.wear.testing.FakePhoneLink
import dev.workout.wear.testing.MainDispatcherRule
import dev.workout.wear.testing.awaitUntil
import dev.workout.wear.testing.stateWith
import dev.workout.wear.testing.weightsExercise
import dev.workout.wear.ui.home.HomeViewModel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class HomeViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun loadingUntilState() = runTest {
        val link = FakePhoneLink()
        val viewModel = HomeViewModel(link)
        viewModel.uiState.test {
            assertTrue(awaitItem().loading)

            link.mutableState.value = stateWith()
            val state = awaitUntil { !it.loading }
            assertFalse(state.loading)
            assertNull(state.error)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun showsRoutines() = runTest {
        val routines = listOf(
            WatchRoutine(id = "r1", name = "Push", exerciseCount = 5),
            WatchRoutine(id = "r2", name = "Legs", exerciseCount = 4),
        )
        val viewModel = HomeViewModel(FakePhoneLink(stateWith(routines = routines)))
        viewModel.uiState.test {
            val state = awaitUntil { !it.loading }
            assertEquals(routines, state.routines)
            assertFalse(state.loading)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun inProgressRoutineNameFromSession() = runTest {
        val link = FakePhoneLink(stateWith(weightsExercise(), routineName = "Push"))
        val viewModel = HomeViewModel(link)
        viewModel.uiState.test {
            // Home offers Resume for the running routine instead of starting a second session.
            assertEquals("Push", awaitUntil { it.inProgressRoutineName != null }.inProgressRoutineName)

            link.mutableState.value = stateWith()
            assertNull(awaitUntil { !it.loading && it.inProgressRoutineName == null }.inProgressRoutineName)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun initSendsRequestState() = runTest {
        val link = FakePhoneLink()
        HomeViewModel(link)
        assertEquals(listOf<WatchCommand>(WatchCommand.RequestState), link.sent)
    }

    @Test
    fun startSendsStart() = runTest {
        val link = FakePhoneLink(stateWith())
        val viewModel = HomeViewModel(link)
        viewModel.uiState.test {
            awaitUntil { !it.loading }
            viewModel.start("r2")
            assertEquals(
                listOf<WatchCommand>(WatchCommand.RequestState, WatchCommand.Start(routineId = "r2")),
                link.sent,
            )
            assertNull(viewModel.uiState.value.error)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun startUnreachableSetsError() = runTest {
        val link = FakePhoneLink(stateWith())
        val viewModel = HomeViewModel(link)
        link.reachable = false
        viewModel.uiState.test {
            assertNull(awaitUntil { !it.loading }.error)
            viewModel.start("r2")
            assertEquals(PHONE_UNREACHABLE, awaitUntil { it.error != null }.error)
            // Only the connect-time refresh got through; the start never reached the phone.
            assertEquals(listOf<WatchCommand>(WatchCommand.RequestState), link.sent)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun refreshClearsErrorWhenReachable() = runTest {
        val link = FakePhoneLink(stateWith())
        val viewModel = HomeViewModel(link)
        link.reachable = false
        viewModel.uiState.test {
            awaitUntil { !it.loading }
            viewModel.refresh()
            assertEquals(PHONE_UNREACHABLE, awaitUntil { it.error != null }.error)

            link.reachable = true
            viewModel.refresh()
            assertNull(awaitUntil { it.error == null }.error)
            assertEquals(
                listOf<WatchCommand>(WatchCommand.RequestState, WatchCommand.RequestState),
                link.sent,
            )
            cancelAndIgnoreRemainingEvents()
        }
    }
}
