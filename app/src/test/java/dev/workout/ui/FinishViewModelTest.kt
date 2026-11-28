package dev.workout.ui

import app.cash.turbine.test
import dev.workout.domain.model.Routine
import dev.workout.domain.model.Session
import dev.workout.domain.model.SessionStatus
import dev.workout.testing.DatabaseTest
import dev.workout.testing.MainDispatcherRule
import dev.workout.testing.awaitUntil
import dev.workout.testing.rawRow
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

    /** Bench: set 1 checked empty (fills 8 × 135), set 2 logged 7 × 140 and checked (140 carries to set 3). OHP: nothing logged. */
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
    fun defaultsAreCurrentTargetsWhateverWasLogged() = runTest {
        val vm = setUp()
        vm.uiState.test {
            val state = awaitUntil { !it.loading }
            assertEquals("Push", state.routineName)
            assertEquals(5, state.items.size)
            // Bench was logged as 8 × 135, 7 × 140 and one unlogged set, but next time starts at
            // the current target, not at what was done.
            val bench = routine.exercises[0]
            with(state.items[0]) {
                assertEquals(bench.id, exerciseId)
                assertEquals("Bench press", name)
                assertEquals(2, checkedSets)
                assertEquals(3, totalSets)
                assertEquals(bench.targetSets, sets)
                assertEquals(bench.targetReps, reps)
                assertEquals(bench.targetWeight, weight, 0.0)
                // What was done is shown read-only.
                assertEquals(listOf(8, 7, null), logged.map { it.reps })
                assertEquals(listOf(135.0, 140.0, 140.0), logged.map { it.weight })
            }
            // Nothing logged: also the current targets.
            val ohp = routine.exercises[1]
            with(state.items[1]) {
                assertEquals(ohp.targetSets, sets)
                assertEquals(ohp.targetReps, reps)
                assertEquals(ohp.targetWeight, weight, 0.0)
                assertTrue(logged.all { it.reps == null && it.weight == null })
            }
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
            vm.onWeightStep(bench, 1)
            val edited = awaitUntil { it.items[0].sets == 4 && it.items[0].reps == 10 && it.items[0].weight == 140.0 }
            assertEquals(140.0, edited.items[0].weight, 0.0)

            vm.onWeightChange(bench, 142.3)
            assertEquals(142.5, awaitUntil { it.items[0].weight != 140.0 }.items[0].weight, 0.0)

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
            clock.advanceMillis(1_000)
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
            // Only the edited reps changed; sets and weight stay at the old targets even though
            // a heavier weight was logged.
            assertEquals(3, targetSets)
            assertEquals(9, targetReps)
            assertEquals(135.0, targetWeight, 0.0)
        }
        // Exercises left at their defaults keep their targets and aren't rewritten.
        assertEquals(routine.exercises.drop(1), updated.exercises.drop(1))
        routine.exercises.drop(1).forEach {
            assertTrue(db.rawRow("exercise", it.id).updatedAt < db.rawRow("exercise", bench).updatedAt)
        }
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
