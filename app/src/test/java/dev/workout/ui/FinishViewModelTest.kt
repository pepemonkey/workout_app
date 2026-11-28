package dev.workout.ui

import app.cash.turbine.test
import dev.workout.domain.model.Routine
import dev.workout.domain.model.Session
import dev.workout.domain.model.SessionStatus
import dev.workout.testing.DatabaseTest
import dev.workout.testing.MainDispatcherRule
import dev.workout.testing.awaitUntil
import dev.workout.ui.finish.FinishItem
import dev.workout.ui.finish.FinishViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FinishViewModelTest : DatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var routine: Routine
    private lateinit var session: Session

    /** Bench: sets 1-2 checked, set 2 edited to 7 × 140. OHP: nothing checked. */
    private suspend fun TestScope.setUp(): FinishViewModel {
        routine = push()
        session = sessionRepository.startSession(routine.id)
        val bench = session.exercises[0].sets
        sessionRepository.setSetCompleted(bench[0].id, true)
        sessionRepository.updateSetReps(bench[1].id, 7)
        sessionRepository.updateSetWeight(bench[1].id, 140.0)
        sessionRepository.setSetCompleted(bench[1].id, true)
        return FinishViewModel(session.id, sessionRepository, routineRepository, backgroundScope)
    }

    @Test
    fun defaultsComeFromCheckedSets() = runTest {
        val vm = setUp()
        vm.uiState.test {
            val state = awaitUntil { !it.loading }
            assertEquals("Push", state.routineName)
            assertEquals(5, state.items.size)
            assertEquals(
                FinishItem(routine.exercises[0].id, "Bench press", checkedSets = 2, totalSets = 3, sets = 2, reps = 7, weight = 140.0),
                state.items[0],
            )
            // No checked sets: keeps current targets.
            val ohp = routine.exercises[1]
            assertEquals(
                FinishItem(ohp.id, "Overhead press", 0, 3, ohp.targetSets, ohp.targetReps, ohp.targetWeight),
                state.items[1],
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun nextTimeValuesAreEditable() = runTest {
        val vm = setUp()
        val bench = routine.exercises[0].id
        vm.uiState.test {
            awaitUntil { !it.loading }
            vm.onSetsStep(bench, 1)
            vm.onRepsChange(bench, 10)
            vm.onWeightStep(bench, -1)
            val edited = awaitUntil { it.items[0].sets == 3 && it.items[0].reps == 10 && it.items[0].weight == 135.0 }
            assertEquals(135.0, edited.items[0].weight, 0.0)

            vm.onWeightChange(bench, 142.3)
            assertEquals(142.5, awaitUntil { it.items[0].weight != 135.0 }.items[0].weight, 0.0)

            vm.onSetsChange(bench, 0)
            assertEquals(FinishViewModel.MIN_SETS, awaitUntil { it.items[0].sets == FinishViewModel.MIN_SETS }.items[0].sets)
            cancelAndIgnoreRemainingEvents()
        }
        // Nothing is written to the targets before Save.
        assertEquals(routine, routineRepository.getRoutine(routine.id))
    }

    @Test
    fun saveCompletesSessionAndWritesTargets() = runTest {
        val vm = setUp()
        val bench = routine.exercises[0].id
        vm.uiState.test {
            awaitUntil { !it.loading }
            vm.onRepsChange(bench, 9)
            vm.onNotesChange("Good day")
            awaitUntil { it.notes == "Good day" && it.items[0].reps == 9 }
            vm.onSave()
            awaitUntil { it.saved }
            cancelAndIgnoreRemainingEvents()
        }

        val finished = sessionRepository.getSession(session.id)!!
        assertEquals(SessionStatus.COMPLETED, finished.status)
        assertEquals(clock.now, finished.completedAt)
        assertEquals("Good day", finished.notes)

        val updated = routineRepository.getRoutine(routine.id)!!
        with(updated.exercises[0]) {
            assertEquals(2, targetSets)
            assertEquals(9, targetReps)
            assertEquals(140.0, targetWeight, 0.0)
        }
        // Unchecked exercises keep their targets.
        assertEquals(routine.exercises.drop(1), updated.exercises.drop(1))
        assertNull(sessionRepository.observeInProgressSession().first())
        assertEquals(listOf(session.id), sessionRepository.observeCompletedSessions().first().map { it.id })
    }

    @Test
    fun backLosesNothing() = runTest {
        val vm = setUp()
        vm.uiState.test {
            awaitUntil { !it.loading }
            vm.onNotesChange("half done")
            awaitUntil { it.notes == "half done" }
            cancelAndIgnoreRemainingEvents()
        }
        // Back = leave without saving. The session is untouched and notes were kept.
        val after = sessionRepository.getSession(session.id)!!
        assertEquals(SessionStatus.IN_PROGRESS, after.status)
        assertEquals(session.exercises.map { it.id }, after.exercises.map { it.id })
        assertTrue(after.exercises[0].sets[0].completed)
        assertEquals(7, after.exercises[0].sets[1].reps)
        assertEquals("half done", after.notes)
        assertEquals(routine, routineRepository.getRoutine(routine.id))

        // Opening Finish again shows the saved notes.
        FinishViewModel(session.id, sessionRepository, routineRepository, backgroundScope).uiState.test {
            assertEquals("half done", awaitUntil { !it.loading }.notes)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun finishingAnAlreadyDiscardedSessionExitsWithoutSaving() = runTest {
        val vm = setUp()
        vm.uiState.test {
            awaitUntil { !it.loading }
            sessionRepository.discardSession(session.id)
            vm.onSave()
            awaitUntil { it.exitToRoutines }
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(SessionStatus.DISCARDED, sessionRepository.getSession(session.id)!!.status)
        assertEquals(routine, routineRepository.getRoutine(routine.id))
    }
}
