package dev.workout.wear.ui

import app.cash.turbine.test
import dev.workout.wear.protocol.WatchCommand
import dev.workout.wear.testing.FakePhoneLink
import dev.workout.wear.testing.MainDispatcherRule
import dev.workout.wear.testing.asDone
import dev.workout.wear.testing.awaitUntil
import dev.workout.wear.testing.cardioExercise
import dev.workout.wear.testing.stateWith
import dev.workout.wear.testing.swimExercise
import dev.workout.wear.testing.weightsExercise
import dev.workout.wear.ui.session.SessionViewModel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SessionViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun threeExercises() =
        listOf(weightsExercise(id = "ex1"), cardioExercise(id = "ex2"), swimExercise(id = "ex3"))

    @Test
    fun opensOnFirstNotDoneExercise() = runTest {
        val done = weightsExercise(id = "ex1").asDone()
        val open = cardioExercise(id = "ex2")
        val last = swimExercise(id = "ex3")
        val viewModel = SessionViewModel(FakePhoneLink(stateWith(done, open, last)))
        viewModel.uiState.test {
            val state = awaitUntil { it.exercise != null }
            assertEquals("session1", state.sessionId)
            assertEquals("Push", state.routineName)
            assertEquals(open, state.exercise)
            assertEquals(1, state.index)
            assertEquals(3, state.count)
            assertTrue(state.hasPrevious)
            assertFalse(state.isLast)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun allDoneOpensLast() = runTest {
        val done = threeExercises().map { it.asDone() }
        val viewModel = SessionViewModel(FakePhoneLink(stateWith(*done.toTypedArray())))
        viewModel.uiState.test {
            val state = awaitUntil { it.exercise != null }
            assertEquals("ex3", state.exercise?.id)
            assertEquals(2, state.index)
            assertEquals(3, state.count)
            assertTrue(state.hasPrevious)
            assertTrue(state.isLast)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun nextAndPreviousMoveAndStopAtEnds() = runTest {
        val viewModel = SessionViewModel(FakePhoneLink(stateWith(*threeExercises().toTypedArray())))
        viewModel.uiState.test {
            val first = awaitUntil { it.exercise != null }
            assertEquals("ex1", first.exercise?.id)
            assertEquals(0, first.index)
            assertFalse(first.hasPrevious)
            assertFalse(first.isLast)

            viewModel.next()
            val second = awaitUntil { it.index == 1 }
            assertEquals("ex2", second.exercise?.id)
            assertTrue(second.hasPrevious)
            assertFalse(second.isLast)

            viewModel.next()
            val last = awaitUntil { it.index == 2 }
            assertEquals("ex3", last.exercise?.id)
            assertTrue(last.isLast)

            viewModel.next()
            assertEquals(2, viewModel.uiState.value.index)

            viewModel.previous()
            assertEquals(1, awaitUntil { it.index == 1 }.index)

            viewModel.previous()
            assertEquals(0, awaitUntil { it.index == 0 }.index)

            viewModel.previous()
            val stayed = viewModel.uiState.value
            assertEquals(0, stayed.index)
            assertFalse(stayed.hasPrevious)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun selectionStaysWhenExerciseBecomesDone() = runTest {
        val first = weightsExercise(id = "ex1")
        val link = FakePhoneLink(stateWith(first, cardioExercise(id = "ex2")))
        val viewModel = SessionViewModel(link)
        viewModel.uiState.test {
            assertEquals(0, awaitUntil { it.exercise != null }.index)

            link.mutableState.value = stateWith(first.asDone(), cardioExercise(id = "ex2"))
            val state = awaitUntil { it.exercise?.isDone == true }
            assertEquals("ex1", state.exercise?.id)
            assertEquals(0, state.index)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun toggleSendsSetCompleted() = runTest {
        val link = FakePhoneLink(stateWith(*threeExercises().toTypedArray()))
        val viewModel = SessionViewModel(link)
        viewModel.uiState.test {
            awaitUntil { it.exercise != null }
            viewModel.toggleSet("ex1-set2", completed = true)
            assertEquals(
                listOf<WatchCommand>(WatchCommand.SetCompleted(setId = "ex1-set2", completed = true)),
                link.sent,
            )
            assertNull(viewModel.uiState.value.error)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun toggleUnreachableSetsError() = runTest {
        val link = FakePhoneLink(stateWith(*threeExercises().toTypedArray()))
        val viewModel = SessionViewModel(link)
        link.reachable = false
        viewModel.uiState.test {
            awaitUntil { it.exercise != null }
            viewModel.toggleSet("ex1-set2", completed = true)
            assertEquals(PHONE_UNREACHABLE, awaitUntil { it.error != null }.error)
            assertTrue(link.sent.isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun noSessionNotLoadingWhenStateArrived() = runTest {
        val viewModel = SessionViewModel(FakePhoneLink(stateWith()))
        viewModel.uiState.test {
            val state = awaitUntil { !it.loading }
            assertFalse(state.loading)
            assertNull(state.sessionId)
            assertNull(state.exercise)
            assertEquals(0, state.index)
            assertEquals(0, state.count)
            assertFalse(state.hasPrevious)
            assertFalse(state.isLast)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
