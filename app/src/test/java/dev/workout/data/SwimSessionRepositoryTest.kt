package dev.workout.data

import dev.workout.domain.model.ExerciseDraft
import dev.workout.domain.model.ExerciseKind
import dev.workout.domain.model.LoggedField
import dev.workout.domain.model.NextTarget
import dev.workout.domain.model.Routine
import dev.workout.domain.model.RoutineDraft
import dev.workout.testing.DatabaseTest
import dev.workout.testing.rawRow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SwimSessionRepositoryTest : DatabaseTest() {

    private suspend fun pool(): Routine = routineRepository.createRoutine(
        RoutineDraft(
            "Pool",
            listOf(
                // Sets given as 3: swim is always stored as one entry.
                ExerciseDraft(
                    null,
                    "Freestyle",
                    3,
                    10,
                    0.0,
                    ExerciseKind.SWIM,
                    targetIntervalSec = 100,
                    targetYards = 100,
                ),
            ),
        ),
    )

    @Test
    fun startSessionCreatesOneSwimEntryWithTargets() = runTest {
        val session = sessionRepository.startSession(pool().id)
        val swim = session.exercises.single()
        assertEquals(ExerciseKind.SWIM, swim.kind)

        val entry = swim.sets.single()
        assertEquals(1, entry.setNumber)
        assertEquals(10, entry.targetReps)
        assertEquals(100, entry.targetYards)
        assertEquals(100, entry.targetIntervalSec)
        assertEquals(0.0, entry.targetWeight, 0.0)
        assertEquals(0, entry.targetDurationSec)
        assertNull(entry.reps)
        assertNull(entry.intervalSec)
    }

    @Test
    fun checkingEmptySwimEntryFillsFromTarget() = runTest {
        val session = sessionRepository.startSession(pool().id)
        val entry = session.exercises.single().sets.single()
        sessionRepository.setSetCompleted(entry.id, true)

        val checked = sessionRepository.getSession(session.id)!!.exercises.single().sets.single()
        assertTrue(checked.completed)
        assertEquals(10, checked.reps)
        assertEquals(100, checked.intervalSec)
    }

    @Test
    fun checkingKeepsEnteredValues() = runTest {
        val session = sessionRepository.startSession(pool().id)
        val entry = session.exercises.single().sets.single()
        sessionRepository.updateSetReps(entry.id, 8)
        sessionRepository.updateSetInterval(entry.id, 110)
        sessionRepository.setSetCompleted(entry.id, true)

        val checked = sessionRepository.getSession(session.id)!!.exercises.single().sets.single()
        assertTrue(checked.completed)
        assertEquals(8, checked.reps)
        assertEquals(110, checked.intervalSec)
    }

    @Test
    fun updateAndClearInterval() = runTest {
        val session = sessionRepository.startSession(pool().id)
        val entry = session.exercises.single().sets.single()

        clock.advanceMillis(1_000)
        sessionRepository.updateSetInterval(entry.id, 95)
        assertEquals(95, sessionRepository.getSession(session.id)!!.exercises.single().sets.single().intervalSec)
        assertEquals(clock.millis(), db.rawRow("session_set", entry.id).updatedAt)

        sessionRepository.clearSetValue(entry.id, LoggedField.INTERVAL)
        assertNull(sessionRepository.getSession(session.id)!!.exercises.single().sets.single().intervalSec)
    }

    @Test
    fun negativeIntervalIsRejected() = runTest {
        val session = sessionRepository.startSession(pool().id)
        val entry = session.exercises.single().sets.single()

        assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking { sessionRepository.updateSetInterval(entry.id, -5) }
        }
        assertNull(sessionRepository.getSession(session.id)!!.exercises.single().sets.single().intervalSec)
    }

    @Test
    fun addAndRemoveSetRejectedForSwim() = runTest {
        val session = sessionRepository.startSession(pool().id)
        val swim = session.exercises.single()

        assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking { sessionRepository.addSet(swim.id) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking { sessionRepository.removeSet(swim.sets.single().id) }
        }
        assertEquals(1, sessionRepository.getSession(session.id)!!.exercises.single().sets.size)
    }

    @Test
    fun finishWritesSwimNextTargets() = runTest {
        val routine = pool()
        val swim = routine.exercises.single()
        val session = sessionRepository.startSession(routine.id)

        // Sets given as 4: a swim exercise keeps its single entry.
        sessionRepository.finishSession(
            session.id,
            listOf(NextTarget(swim.id, sets = 4, reps = 12, weight = 0.0, intervalSec = 95, yards = 50)),
            null,
        )

        val updated = routineRepository.getRoutine(routine.id)!!.exercises.single()
        assertEquals(1, updated.targetSets)
        assertEquals(12, updated.targetReps)
        assertEquals(95, updated.targetIntervalSec)
        assertEquals(50, updated.targetYards)
    }

    @Test
    fun finishWithNullSwimValuesKeepsStored() = runTest {
        val routine = pool()
        val swim = routine.exercises.single()
        val session = sessionRepository.startSession(routine.id)

        sessionRepository.finishSession(session.id, listOf(NextTarget(swim.id, 1, 10, 0.0)), null)

        val stored = routineRepository.getRoutine(routine.id)!!.exercises.single()
        assertEquals(100, stored.targetIntervalSec)
        assertEquals(100, stored.targetYards)
    }
}
