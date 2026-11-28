package dev.workout.data

import app.cash.turbine.test
import dev.workout.domain.model.NextTarget
import dev.workout.domain.model.SessionStatus
import dev.workout.domain.repository.SessionAlreadyInProgressException
import dev.workout.testing.DatabaseTest
import dev.workout.testing.rawRow
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SessionRepositoryTest : DatabaseTest() {

    @Test
    fun startingSessionCopiesNamesAndCreatesTargetSetRows() = runTest {
        val push = push()

        val session = sessionRepository.startSession(push.id)

        assertEquals(SessionStatus.IN_PROGRESS, session.status)
        assertEquals("Push", session.routineName)
        assertEquals(push.id, session.routineId)
        assertEquals(clock.now, session.startedAt)
        assertEquals(ZoneId.of("America/Chicago"), session.zoneId)
        assertNull(session.completedAt)
        assertEquals(push.exercises.map { it.name }, session.exercises.map { it.exerciseName })
        assertEquals(push.exercises.map { it.id }, session.exercises.map { it.exerciseId })
        session.exercises.zip(push.exercises).forEach { (sessionExercise, exercise) ->
            assertEquals(exercise.targetSets, sessionExercise.sets.size)
            assertEquals((1..exercise.targetSets).toList(), sessionExercise.sets.map { it.setNumber })
            // Target snapshot from the exercise; nothing logged yet.
            assertTrue(sessionExercise.sets.all { it.targetReps == exercise.targetReps })
            assertTrue(sessionExercise.sets.all { it.targetWeight == exercise.targetWeight })
            assertTrue(sessionExercise.sets.all { it.reps == null && it.weight == null })
            assertTrue(sessionExercise.sets.none { it.completed })
        }
        // Rows actually stored, not just returned.
        val stored = db.sessionDao().getSessionExercises(session.id)
        assertEquals(push.exercises.map { it.name }, stored.map { it.exerciseName })
        assertEquals(15, db.sessionDao().getSetsForSession(session.id).size)
    }

    @Test
    fun onlyOneSessionCanBeInProgress() = runTest {
        val routines = seed()
        val first = sessionRepository.startSession(routines[0].id)

        val error = assertThrows(SessionAlreadyInProgressException::class.java) {
            kotlinx.coroutines.runBlocking { sessionRepository.startSession(routines[1].id) }
        }
        assertEquals(first.id, error.sessionId)
        assertEquals(first.id, sessionRepository.observeInProgressSession().first()?.id)

        sessionRepository.discardSession(first.id)
        val second = sessionRepository.startSession(routines[1].id)
        assertEquals(second.id, sessionRepository.observeInProgressSession().first()?.id)
    }

    @Test
    fun editingWeightCarriesDownToLaterUncheckedSetsOnly() = runTest {
        val session = sessionRepository.startSession(push().id)
        val bench = session.exercises[0]
        sessionRepository.addSet(bench.id) // 4 sets
        val sets = sessionRepository.getSession(session.id)!!.exercises[0].sets
        sessionRepository.setSetCompleted(sets[2].id, true)

        sessionRepository.updateSetWeight(sets[1].id, 145.0)

        val after = sessionRepository.getSession(session.id)!!
        // Set 1 is above the edit, set 3 is checked (filled from its target): neither changes.
        assertEquals(listOf(null, 145.0, 135.0, 145.0), after.exercises[0].sets.map { it.weight })
        // Targets are never touched by logging.
        assertTrue(after.exercises[0].sets.all { it.targetWeight == 135.0 })
        // Other exercises untouched.
        assertNull(after.exercises[1].sets[0].weight)
    }

    @Test
    fun weightIsRoundedToHalfPound() = runTest {
        val session = sessionRepository.startSession(push().id)
        val set = session.exercises[0].sets[0]
        sessionRepository.updateSetWeight(set.id, 137.3)
        assertEquals(137.5, sessionRepository.getSession(session.id)!!.exercises[0].sets[0].weight!!, 0.0)
    }

    @Test
    fun editRepsAndCheckOff() = runTest {
        val session = sessionRepository.startSession(push().id)
        val set = session.exercises[0].sets[0]

        sessionRepository.updateSetReps(set.id, 6)
        sessionRepository.setSetCompleted(set.id, true)

        val after = sessionRepository.getSession(session.id)!!.exercises[0]
        // Entered reps are kept; the missing weight is filled from the target.
        assertEquals(6, after.sets[0].reps)
        assertEquals(135.0, after.sets[0].weight)
        assertTrue(after.sets[0].completed)
        assertNull(after.sets[1].reps)
        assertFalse(after.isDone)

        after.sets.drop(1).forEach { sessionRepository.setSetCompleted(it.id, true) }
        assertTrue(sessionRepository.getSession(session.id)!!.exercises[0].isDone)
    }

    @Test
    fun checkingAnEmptySetFillsItFromTheTarget() = runTest {
        val session = sessionRepository.startSession(push().id)
        val set = session.exercises[0].sets[0]

        sessionRepository.setSetCompleted(set.id, true)

        val checked = sessionRepository.getSession(session.id)!!.exercises[0].sets[0]
        assertEquals(8, checked.reps)
        assertEquals(135.0, checked.weight)
        assertTrue(checked.completed)
    }

    @Test
    fun checkingAFilledSetKeepsItsValuesAndUncheckingKeepsThem() = runTest {
        val session = sessionRepository.startSession(push().id)
        val set = session.exercises[0].sets[0]
        sessionRepository.updateSetReps(set.id, 5)
        sessionRepository.updateSetWeight(set.id, 150.0)

        sessionRepository.setSetCompleted(set.id, true)
        var stored = sessionRepository.getSession(session.id)!!.exercises[0].sets[0]
        assertEquals(5, stored.reps)
        assertEquals(150.0, stored.weight)

        sessionRepository.setSetCompleted(set.id, false)
        stored = sessionRepository.getSession(session.id)!!.exercises[0].sets[0]
        assertFalse(stored.completed)
        assertEquals(5, stored.reps)
        assertEquals(150.0, stored.weight)
    }

    @Test
    fun addSetCopiesLastSetTargetAndLeavesItUnlogged() = runTest {
        val session = sessionRepository.startSession(push().id)
        val bench = session.exercises[0]
        sessionRepository.updateSetReps(bench.sets[2].id, 5)
        sessionRepository.updateSetWeight(bench.sets[2].id, 155.0)
        sessionRepository.setSetCompleted(bench.sets[2].id, true)

        sessionRepository.addSet(bench.id)

        val sets = sessionRepository.getSession(session.id)!!.exercises[0].sets
        assertEquals(4, sets.size)
        val added = sets.last()
        assertEquals(4, added.setNumber)
        assertEquals(8, added.targetReps)
        assertEquals(135.0, added.targetWeight, 0.0)
        assertNull(added.reps)
        assertNull(added.weight)
        assertFalse(added.completed)
    }

    @Test
    fun addSetAfterRemovingEverySetUsesExerciseTargets() = runTest {
        val push = push()
        val session = sessionRepository.startSession(push.id)
        val bench = session.exercises[0]
        bench.sets.forEach { sessionRepository.removeSet(it.id) }

        sessionRepository.addSet(bench.id)

        val added = sessionRepository.getSession(session.id)!!.exercises[0].sets.single()
        assertEquals(1, added.setNumber)
        assertEquals(push.exercises[0].targetReps, added.targetReps)
        assertEquals(push.exercises[0].targetWeight, added.targetWeight, 0.0)
        assertNull(added.reps)
    }

    @Test
    fun finishWritesOnlyTargetsThatChanged() = runTest {
        val push = push()
        val session = sessionRepository.startSession(push.id)
        val (bench, ohp) = push.exercises
        clock.advanceMillis(5_000)

        sessionRepository.finishSession(
            session.id,
            listOf(
                NextTarget(bench.id, bench.targetSets, bench.targetReps, bench.targetWeight), // unchanged
                NextTarget(ohp.id, ohp.targetSets, ohp.targetReps, 90.0),
            ),
            notes = null,
        )

        assertTrue(db.rawRow("exercise", bench.id).updatedAt < clock.millis())
        assertEquals(clock.millis(), db.rawRow("exercise", ohp.id).updatedAt)
        assertEquals(90.0, routineRepository.getRoutine(push.id)!!.exercises[1].targetWeight, 0.0)
    }

    @Test
    fun removeSetSoftDeletesAndRenumbers() = runTest {
        val session = sessionRepository.startSession(push().id)
        val bench = session.exercises[0]

        sessionRepository.removeSet(bench.sets[0].id)

        val sets = sessionRepository.getSession(session.id)!!.exercises[0].sets
        assertEquals(listOf(bench.sets[1].id, bench.sets[2].id), sets.map { it.id })
        assertEquals(listOf(1, 2), sets.map { it.setNumber })
        // The row still exists, soft-deleted.
        assertEquals(clock.millis(), db.rawRow("session_set", bench.sets[0].id).deletedAt)
    }

    @Test
    fun discardLeavesTargetsUnchangedAndHidesSessionFromHistory() = runTest {
        val push = push()
        val session = sessionRepository.startSession(push.id)
        val set = session.exercises[0].sets[0]
        sessionRepository.updateSetWeight(set.id, 200.0)
        sessionRepository.setSetCompleted(set.id, true)

        sessionRepository.discardSession(session.id)

        assertEquals(SessionStatus.DISCARDED, sessionRepository.getSession(session.id)!!.status)
        assertEquals(push, routineRepository.getRoutine(push.id))
        assertNull(sessionRepository.observeInProgressSession().first())
        assertTrue(sessionRepository.observeCompletedSessions().first().isEmpty())
    }

    @Test
    fun finishWritesTargetsAndCompletesSession() = runTest {
        val push = push()
        val session = sessionRepository.startSession(push.id)
        clock.advanceMillis(60_000)
        val bench = push.exercises[0]
        val ohp = push.exercises[1]

        sessionRepository.finishSession(
            session.id,
            listOf(
                NextTarget(bench.id, sets = 4, reps = 6, weight = 140.0),
                NextTarget(ohp.id, sets = 2, reps = 10, weight = 82.5),
            ),
            notes = "felt strong",
        )

        val finished = sessionRepository.getSession(session.id)!!
        assertEquals(SessionStatus.COMPLETED, finished.status)
        assertEquals(clock.now, finished.completedAt)
        assertEquals("felt strong", finished.notes)
        val routine = routineRepository.getRoutine(push.id)!!
        with(routine.exercises[0]) {
            assertEquals(4, targetSets); assertEquals(6, targetReps); assertEquals(140.0, targetWeight, 0.0)
        }
        with(routine.exercises[1]) {
            assertEquals(2, targetSets); assertEquals(10, targetReps); assertEquals(82.5, targetWeight, 0.0)
        }
        // Exercises without a NextTarget keep theirs.
        assertEquals(push.exercises.drop(2), routine.exercises.drop(2))
        assertNull(sessionRepository.observeInProgressSession().first())
    }

    @Test
    fun finishIsOneTransaction() = runTest {
        val push = push()
        val session = sessionRepository.startSession(push.id)

        // The second target is invalid, so the whole save must roll back, including the status
        // change and the first target that were written before it.
        val result = runCatching {
            sessionRepository.finishSession(
                session.id,
                listOf(
                    NextTarget(push.exercises[0].id, sets = 5, reps = 5, weight = 200.0),
                    NextTarget("missing-exercise", sets = 1, reps = 1, weight = 1.0),
                ),
                notes = "x",
            )
        }

        assertTrue(result.isFailure)
        val after = sessionRepository.getSession(session.id)!!
        assertEquals(SessionStatus.IN_PROGRESS, after.status)
        assertNull(after.completedAt)
        assertNull(after.notes)
        assertEquals(push, routineRepository.getRoutine(push.id))
    }

    @Test
    fun finishRejectsTargetsForAnotherRoutinesExercise() = runTest {
        val (push, legs) = seed()
        val session = sessionRepository.startSession(push.id)

        val result = runCatching {
            sessionRepository.finishSession(
                session.id,
                listOf(NextTarget(legs.exercises[0].id, sets = 1, reps = 1, weight = 1.0)),
                notes = null,
            )
        }

        assertTrue(result.isFailure)
        assertEquals(SessionStatus.IN_PROGRESS, sessionRepository.getSession(session.id)!!.status)
        assertEquals(legs, routineRepository.getRoutine(legs.id))
    }

    @Test
    fun finishedSessionIsReadOnly() = runTest {
        val session = sessionRepository.startSession(push().id)
        sessionRepository.finishSession(session.id, emptyList(), null)
        val set = session.exercises[0].sets[0]

        assertTrue(runCatching { sessionRepository.updateSetReps(set.id, 1) }.isFailure)
        assertTrue(runCatching { sessionRepository.discardSession(session.id) }.isFailure)
        assertEquals(SessionStatus.COMPLETED, sessionRepository.getSession(session.id)!!.status)
    }

    @Test
    fun observedSessionReflectsEveryChange() = runTest {
        val session = sessionRepository.startSession(push().id)
        val set = session.exercises[0].sets[0]

        sessionRepository.observeSession(session.id).test {
            assertEquals(false, awaitItem()!!.exercises[0].sets[0].completed)
            sessionRepository.setSetCompleted(set.id, true)
            assertEquals(true, awaitItem()!!.exercises[0].sets[0].completed)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
