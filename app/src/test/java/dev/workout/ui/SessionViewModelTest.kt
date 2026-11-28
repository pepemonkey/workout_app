package dev.workout.ui

import app.cash.turbine.test
import dev.workout.domain.model.Session
import dev.workout.domain.model.SessionStatus
import dev.workout.testing.DatabaseTest
import dev.workout.testing.MainDispatcherRule
import dev.workout.testing.awaitUntil
import dev.workout.ui.session.SessionViewModel
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SessionViewModelTest : DatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private suspend fun TestScope.setUp(): Pair<Session, SessionViewModel> {
        val session = sessionRepository.startSession(push().id)
        return session to SessionViewModel(session.id, sessionRepository, backgroundScope)
    }

    @Test
    fun showsExercisesWithPrefilledSets() = runTest {
        val (session, vm) = setUp()
        vm.uiState.test {
            val state = awaitUntil { !it.loading }
            assertEquals("Push", state.routineName)
            assertEquals(session.exercises, state.exercises)
            assertEquals(listOf(3, 3, 3, 3, 3), state.exercises.map { it.sets.size })
            assertEquals(135.0, state.exercises[0].sets[0].targetWeight, 0.0)
            assertEquals(8, state.exercises[0].sets[0].targetReps)
            assertTrue(state.exercises.flatMap { it.sets }.all { it.reps == null && it.weight == null })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun editSetRepsAndWeightSavesImmediately() = runTest {
        val (session, vm) = setUp()
        val sets = session.exercises[0].sets
        vm.uiState.test {
            awaitUntil { !it.loading }
            vm.onRepsChange(sets[0].id, 6)
            awaitUntil { it.exercises[0].sets[0].reps == 6 }

            vm.onWeightChange(sets[1].id, 145.0)
            val state = awaitUntil { it.exercises[0].sets[1].weight == 145.0 }
            // Carried down to the later unchecked set, not up.
            assertEquals(listOf(null, 145.0, 145.0), state.exercises[0].sets.map { it.weight })
            cancelAndIgnoreRemainingEvents()
        }
        val stored = sessionRepository.getSession(session.id)!!.exercises[0].sets
        assertEquals(6, stored[0].reps)
        assertEquals(listOf(null, 145.0, 145.0), stored.map { it.weight })
    }

    @Test
    fun steppersChangeRepsByOneAndWeightByFive() = runTest {
        val (session, vm) = setUp()
        val set = session.exercises[0].sets[0]
        vm.uiState.test {
            awaitUntil { !it.loading }
            vm.onRepsStep(set.id, 1)
            vm.onRepsStep(set.id, 1)
            vm.onRepsStep(set.id, -1)
            awaitUntil { it.exercises[0].sets[0].reps == 9 }

            vm.onWeightStep(set.id, 1)
            vm.onWeightStep(set.id, 1)
            val state = awaitUntil { it.exercises[0].sets[0].weight == 145.0 }
            assertEquals(listOf(145.0, 145.0, 145.0), state.exercises[0].sets.map { it.weight })

            vm.onWeightStep(set.id, -1)
            awaitUntil { it.exercises[0].sets[0].weight == 140.0 }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun checkingAnUnloggedSetFillsItFromTheTargetButKeepsEnteredValues() = runTest {
        val (session, vm) = setUp()
        val sets = session.exercises[0].sets
        vm.uiState.test {
            awaitUntil { !it.loading }
            vm.onCheckedChange(sets[0].id, true)
            val filled = awaitUntil { it.exercises[0].sets[0].completed }.exercises[0].sets[0]
            assertEquals(8, filled.reps)
            assertEquals(135.0, filled.weight)

            vm.onRepsChange(sets[1].id, 6)
            vm.onCheckedChange(sets[1].id, true)
            val kept = awaitUntil { it.exercises[0].sets[1].completed }.exercises[0].sets[1]
            assertEquals(6, kept.reps)
            assertEquals(135.0, kept.weight) // only the missing value was filled
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun checkingOffAllSetsMarksExerciseDone() = runTest {
        val (session, vm) = setUp()
        val sets = session.exercises[0].sets
        vm.uiState.test {
            awaitUntil { !it.loading }
            vm.onCheckedChange(sets[0].id, true)
            val partial = awaitUntil { it.exercises[0].sets[0].completed }
            assertFalse(partial.exercises[0].isDone)

            sets.drop(1).forEach { vm.onCheckedChange(it.id, true) }
            val done = awaitUntil { it.exercises[0].isDone }
            assertFalse(done.exercises[1].isDone)

            vm.onCheckedChange(sets[2].id, false)
            awaitUntil { !it.exercises[0].isDone }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun addAndRemoveSets() = runTest {
        val (session, vm) = setUp()
        val bench = session.exercises[0]
        vm.uiState.test {
            awaitUntil { !it.loading }
            vm.onRepsChange(bench.sets[2].id, 5)
            vm.onAddSet(bench.id)
            val added = awaitUntil { it.exercises[0].sets.size == 4 }
            assertEquals(8, added.exercises[0].sets[3].targetReps)
            assertEquals(null, added.exercises[0].sets[3].reps)
            assertEquals(135.0, added.exercises[0].sets[3].targetWeight, 0.0)

            vm.onRemoveSet(bench.sets[0].id)
            val removed = awaitUntil { it.exercises[0].sets.size == 3 }
            assertEquals(listOf(1, 2, 3), removed.exercises[0].sets.map { it.setNumber })
            assertTrue(removed.exercises[0].sets.none { it.id == bench.sets[0].id })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun finishOpensFinishScreenEvenWithUncheckedSets() = runTest {
        val (session, vm) = setUp()
        vm.uiState.test {
            awaitUntil { !it.loading }
            vm.onFinishClick()
            awaitUntil { it.openFinish }
            vm.onNavigated()
            awaitUntil { !it.openFinish }
            cancelAndIgnoreRemainingEvents()
        }
        // Opening Finish doesn't change the session.
        assertEquals(SessionStatus.IN_PROGRESS, sessionRepository.getSession(session.id)!!.status)
    }

    @Test
    fun discardAsksForConfirmationThenDiscards() = runTest {
        val (session, vm) = setUp()
        vm.uiState.test {
            awaitUntil { !it.loading }
            vm.onDiscardClick()
            awaitUntil { it.showDiscardConfirm }
            vm.onDiscardDismiss()
            awaitUntil { !it.showDiscardConfirm }
            assertEquals(SessionStatus.IN_PROGRESS, sessionRepository.getSession(session.id)!!.status)

            vm.onDiscardClick()
            awaitUntil { it.showDiscardConfirm }
            vm.onDiscardConfirm()
            awaitUntil { it.exitToRoutines }
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(SessionStatus.DISCARDED, sessionRepository.getSession(session.id)!!.status)
    }

    @Test
    fun reopeningSessionAfterRestartShowsSavedState() = runTest {
        val (session, vm) = setUp()
        val set = session.exercises[1].sets[0]
        vm.uiState.test {
            awaitUntil { !it.loading }
            vm.onCheckedChange(set.id, true)
            vm.onRepsChange(set.id, 4)
            awaitUntil { it.exercises[1].sets[0].reps == 4 && it.exercises[1].sets[0].completed }
            cancelAndIgnoreRemainingEvents()
        }
        // A new ViewModel (as after process death) reads everything back from the database.
        SessionViewModel(session.id, sessionRepository, backgroundScope).uiState.test {
            val state = awaitUntil { !it.loading }
            assertTrue(state.exercises[1].sets[0].completed)
            assertEquals(4, state.exercises[1].sets[0].reps)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
