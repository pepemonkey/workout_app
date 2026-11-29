package dev.workout.ui

import android.database.sqlite.SQLiteFullException
import app.cash.turbine.test
import dev.workout.domain.model.ExerciseDraft
import dev.workout.domain.model.ExerciseKind
import dev.workout.domain.model.LoggedField
import dev.workout.domain.model.NextTarget
import dev.workout.domain.model.Routine
import dev.workout.domain.model.RoutineDraft
import dev.workout.domain.model.SessionStatus
import dev.workout.domain.repository.RoutineRepository
import dev.workout.domain.repository.SessionRepository
import dev.workout.testing.DatabaseTest
import dev.workout.testing.MainDispatcherRule
import dev.workout.testing.awaitUntil
import dev.workout.testing.rawRow
import dev.workout.ui.editor.RoutineEditorViewModel
import dev.workout.ui.finish.FinishViewModel
import dev.workout.ui.session.SessionViewModel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ClearAndSaveErrorTest : DatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private suspend fun mixed(): Routine = routineRepository.createRoutine(
        RoutineDraft(
            "Mixed",
            listOf(
                ExerciseDraft(null, "Bench press", 3, 8, 135.0),
                ExerciseDraft(null, "Run", 1, 0, 0.0, ExerciseKind.CARDIO, 30 * 60, 3.0),
            ),
        ),
    )

    // Clearing a logged value

    @Test
    fun clearingAWeightsValueSetsOnlyThatFieldBackToNotLogged() = runTest {
        val session = sessionRepository.startSession(mixed().id)
        val sets = session.exercises[0].sets
        sessionRepository.updateSetReps(sets[0].id, 7)
        sessionRepository.updateSetWeight(sets[0].id, 140.0) // carries down to sets 2 and 3
        sessionRepository.setSetCompleted(sets[0].id, true)
        clock.advanceMillis(1_000)

        sessionRepository.clearSetValue(sets[0].id, LoggedField.REPS)

        val after = sessionRepository.getSession(session.id)!!.exercises[0].sets
        assertNull(after[0].reps)
        assertEquals(140.0, after[0].weight!!, 0.0)
        assertTrue(after[0].completed)
        assertEquals(clock.millis(), db.rawRow("session_set", sets[0].id).updatedAt)

        sessionRepository.clearSetValue(sets[0].id, LoggedField.WEIGHT)
        val cleared = sessionRepository.getSession(session.id)!!.exercises[0].sets
        assertNull(cleared[0].weight)
        // Clearing a weight carries down like any other weight edit.
        assertEquals(listOf(null, null), cleared.drop(1).map { it.weight })
    }

    @Test
    fun backspacingAWeightToEmptyLeavesNoPartialValuesOnLaterSets() = runTest {
        val session = sessionRepository.startSession(mixed().id)
        val sets = session.exercises[0].sets
        sessionRepository.setSetCompleted(sets[2].id, true) // checked: never carried into
        // The field saves on each keystroke: "135" → "13" → "1" → "".
        listOf(135.0, 13.0, 1.0).forEach { sessionRepository.updateSetWeight(sets[0].id, it) }
        sessionRepository.clearSetValue(sets[0].id, LoggedField.WEIGHT)

        val after = sessionRepository.getSession(session.id)!!.exercises[0].sets
        assertEquals(listOf(null, null), after.take(2).map { it.weight })
        assertEquals(sets[2].targetWeight, after[2].weight!!, 0.0)
    }

    @Test
    fun clearingAnAlreadyEmptyValueWritesNothing() = runTest {
        val session = sessionRepository.startSession(mixed().id)
        val set = session.exercises[0].sets[0]
        val created = db.rawRow("session_set", set.id).updatedAt
        clock.advanceMillis(1_000)
        sessionRepository.clearSetValue(set.id, LoggedField.REPS)
        assertEquals(created, db.rawRow("session_set", set.id).updatedAt)
    }

    @Test
    fun clearingCardioValues() = runTest {
        val session = sessionRepository.startSession(mixed().id)
        val entry = session.exercises[1].sets.single()
        sessionRepository.setSetCompleted(entry.id, true) // fills 30:00 and 3 mi

        sessionRepository.clearSetValue(entry.id, LoggedField.DURATION)
        sessionRepository.clearSetValue(entry.id, LoggedField.DISTANCE)

        val after = sessionRepository.getSession(session.id)!!.exercises[1].sets.single()
        assertNull(after.durationSec)
        assertNull(after.distance)
        assertTrue(after.completed)
    }

    @Test
    fun sessionViewModelClearsAField() = runTest {
        val session = sessionRepository.startSession(mixed().id)
        val vm = SessionViewModel(session.id, sessionRepository, backgroundScope)
        val set = session.exercises[0].sets[0]
        vm.uiState.test {
            awaitUntil { !it.loading }
            vm.onRepsChange(set.id, 9)
            awaitUntil { it.exercises[0].sets[0].reps == 9 }
            vm.onClear(set.id, LoggedField.REPS)
            awaitUntil { it.exercises[0].sets[0].reps == null }
            cancelAndIgnoreRemainingEvents()
        }
    }

    // Unexpected save failures

    @Test
    fun finishShowsAnErrorOnAnUnexpectedFailureAndCanRetry() = runTest {
        val session = sessionRepository.startSession(mixed().id)
        var failNext = true
        val flaky = object : SessionRepository by sessionRepository {
            override suspend fun finishSession(sessionId: String, nextTargets: List<NextTarget>, notes: String?) {
                if (failNext) {
                    failNext = false
                    throw SQLiteFullException("disk full")
                }
                sessionRepository.finishSession(sessionId, nextTargets, notes)
            }
        }
        val vm = FinishViewModel(session.id, flaky, routineRepository, backgroundScope)
        vm.uiState.test {
            awaitUntil { !it.loading }
            vm.onSave()
            val failed = awaitUntil { it.error != null }
            assertFalse(failed.saving)
            assertFalse(failed.saved)
            assertEquals(SessionStatus.IN_PROGRESS, sessionRepository.getSession(session.id)!!.status)

            vm.onSave()
            awaitUntil { it.saved }
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(SessionStatus.COMPLETED, sessionRepository.getSession(session.id)!!.status)
    }

    @Test
    fun editorShowsAnErrorOnAnUnexpectedSaveFailure() = runTest {
        val routine = mixed()
        val failing = object : RoutineRepository by routineRepository {
            override suspend fun updateRoutine(id: String, draft: RoutineDraft): Routine =
                throw SQLiteFullException("disk full")
        }
        val vm = RoutineEditorViewModel(routine.id, failing, sessionRepository)
        vm.uiState.test {
            awaitUntil { !it.loading }
            vm.onNameChange("Renamed")
            awaitUntil { it.dirty }
            vm.onSave()
            val failed = awaitUntil { it.error != null }
            assertNotNull(failed.error)
            assertFalse(failed.saving)
            assertFalse(failed.close)
            assertTrue(failed.canSave)
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals("Mixed", routineRepository.getRoutine(routine.id)!!.name)
    }
}
