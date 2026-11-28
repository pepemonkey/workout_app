package dev.workout.data

import dev.workout.domain.model.ExerciseDraft
import dev.workout.domain.model.ExerciseKind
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
class CardioRepositoryTest : DatabaseTest() {

    private suspend fun mixed(): Routine = routineRepository.createRoutine(
        RoutineDraft(
            "Mixed",
            listOf(
                ExerciseDraft(null, "Bench press", 3, 8, 135.0),
                // Sets given as 4: cardio is always stored as one entry.
                ExerciseDraft(null, "Run", 4, 0, 0.0, ExerciseKind.CARDIO, 30 * 60, 3.004),
            ),
        ),
    )

    @Test
    fun createStoresKindAndCardioTargets() = runTest {
        val (bench, run) = mixed().exercises
        assertEquals(ExerciseKind.WEIGHTS, bench.kind)
        assertEquals(ExerciseKind.CARDIO, run.kind)
        assertEquals(1, run.targetSets)
        assertEquals(1800, run.targetDurationSec)
        assertEquals(3.0, run.targetDistance, 0.0)
        assertEquals("CARDIO", db.rawRow("exercise", run.id)["kind"])
    }

    @Test
    fun switchingKindChangesOnlyThatRow() = runTest {
        val routine = mixed()
        val (bench, run) = routine.exercises
        val created = clock.millis()
        clock.advanceMillis(1_000)

        val updated = routineRepository.updateRoutine(
            routine.id,
            RoutineDraft(
                "Mixed",
                listOf(
                    ExerciseDraft(bench.id, bench.name, 3, 8, 135.0, ExerciseKind.CARDIO, 20 * 60, 2.0),
                    ExerciseDraft(run.id, run.name, run.targetSets, run.targetReps, run.targetWeight, run.kind, run.targetDurationSec, run.targetDistance),
                ),
            ),
        )
        val (newBench, newRun) = updated.exercises
        assertEquals(bench.id, newBench.id)
        assertEquals(ExerciseKind.CARDIO, newBench.kind)
        assertEquals(1, newBench.targetSets)
        assertEquals(1200, newBench.targetDurationSec)
        assertEquals(clock.millis(), db.rawRow("exercise", bench.id).updatedAt)
        assertEquals(run, newRun)
        assertEquals(created, db.rawRow("exercise", run.id).updatedAt)
    }

    @Test
    fun startingCreatesOneCardioEntryWithTargetSnapshot() = runTest {
        val session = sessionRepository.startSession(mixed().id)
        val (bench, run) = session.exercises
        assertEquals(ExerciseKind.WEIGHTS, bench.kind)
        assertEquals(3, bench.sets.size)
        assertTrue(bench.sets.all { it.targetDurationSec == 0 && it.durationSec == null })

        assertEquals(ExerciseKind.CARDIO, run.kind)
        val entry = run.sets.single()
        assertEquals(1800, entry.targetDurationSec)
        assertEquals(3.0, entry.targetDistance, 0.0)
        assertNull(entry.durationSec)
        assertNull(entry.distance)
        assertNull(entry.reps)
        assertNull(entry.weight)
    }

    @Test
    fun checkingAnEmptyCardioEntryFillsItFromTheTarget() = runTest {
        val session = sessionRepository.startSession(mixed().id)
        val entry = session.exercises[1].sets.single()
        sessionRepository.setSetCompleted(entry.id, true)

        val checked = sessionRepository.getSession(session.id)!!.exercises[1].sets.single()
        assertTrue(checked.completed)
        assertEquals(1800, checked.durationSec)
        assertEquals(3.0, checked.distance!!, 0.0)
        assertNull(checked.reps)
        assertNull(checked.weight)
    }

    @Test
    fun checkingAFilledCardioEntryKeepsItsValues() = runTest {
        val session = sessionRepository.startSession(mixed().id)
        val entry = session.exercises[1].sets.single()
        sessionRepository.updateSetDuration(entry.id, 28 * 60 + 30)
        sessionRepository.updateSetDistance(entry.id, 3.106)
        sessionRepository.setSetCompleted(entry.id, true)

        val checked = sessionRepository.getSession(session.id)!!.exercises[1].sets.single()
        assertTrue(checked.completed)
        assertEquals(28 * 60 + 30, checked.durationSec)
        assertEquals(3.11, checked.distance!!, 0.0)
    }

    @Test
    fun partlyLoggedCardioEntryFillsOnlyTheMissingPart() = runTest {
        val session = sessionRepository.startSession(mixed().id)
        val entry = session.exercises[1].sets.single()
        sessionRepository.updateSetDuration(entry.id, 25 * 60)
        sessionRepository.setSetCompleted(entry.id, true)

        val checked = sessionRepository.getSession(session.id)!!.exercises[1].sets.single()
        assertEquals(25 * 60, checked.durationSec)
        assertEquals(3.0, checked.distance!!, 0.0)
    }

    @Test
    fun cardioEntryCantBeAddedToOrRemoved() = runTest {
        val session = sessionRepository.startSession(mixed().id)
        val run = session.exercises[1]
        assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking { sessionRepository.addSet(run.id) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking { sessionRepository.removeSet(run.sets.single().id) }
        }
        assertEquals(1, sessionRepository.getSession(session.id)!!.exercises[1].sets.size)
    }

    @Test
    fun finishWritesOnlyChangedCardioTargets() = runTest {
        val routine = mixed()
        val (bench, run) = routine.exercises
        val created = clock.millis()
        val session = sessionRepository.startSession(routine.id)
        clock.advanceMillis(1_000)

        sessionRepository.finishSession(
            session.id,
            listOf(
                NextTarget(bench.id, bench.targetSets, bench.targetReps, bench.targetWeight), // unchanged
                NextTarget(run.id, run.targetSets, run.targetReps, run.targetWeight, durationSec = 35 * 60, distance = 3.5),
            ),
            null,
        )

        val newRun = routineRepository.getRoutine(routine.id)!!.exercises[1]
        assertEquals(35 * 60, newRun.targetDurationSec)
        assertEquals(3.5, newRun.targetDistance, 0.0)
        assertEquals(1, newRun.targetSets)
        assertEquals(clock.millis(), db.rawRow("exercise", run.id).updatedAt)
        assertEquals(created, db.rawRow("exercise", bench.id).updatedAt)
    }

    @Test
    fun finishWithUnchangedCardioTargetsWritesNothing() = runTest {
        val routine = mixed()
        val run = routine.exercises[1]
        val created = clock.millis()
        val session = sessionRepository.startSession(routine.id)
        clock.advanceMillis(1_000)

        sessionRepository.finishSession(
            session.id,
            listOf(NextTarget(run.id, 1, run.targetReps, run.targetWeight, run.targetDurationSec, run.targetDistance)),
            null,
        )
        assertEquals(created, db.rawRow("exercise", run.id).updatedAt)
    }

    @Test
    fun cardioWritesSetUpdatedAtFromTheClockAndNoOpsDont() = runTest {
        val session = sessionRepository.startSession(mixed().id)
        val entry = session.exercises[1].sets.single()

        clock.advanceMillis(1_000)
        sessionRepository.updateSetDuration(entry.id, 25 * 60)
        val afterDuration = clock.millis()
        assertEquals(afterDuration, db.rawRow("session_set", entry.id).updatedAt)

        clock.advanceMillis(1_000)
        sessionRepository.updateSetDuration(entry.id, 25 * 60) // unchanged
        assertEquals(afterDuration, db.rawRow("session_set", entry.id).updatedAt)

        sessionRepository.updateSetDistance(entry.id, 2.5)
        val afterDistance = clock.millis()
        assertEquals(afterDistance, db.rawRow("session_set", entry.id).updatedAt)

        clock.advanceMillis(1_000)
        sessionRepository.updateSetDistance(entry.id, 2.5) // unchanged
        assertEquals(afterDistance, db.rawRow("session_set", entry.id).updatedAt)

        sessionRepository.setSetCompleted(entry.id, true)
        assertEquals(clock.millis(), db.rawRow("session_set", entry.id).updatedAt)
    }

    @Test
    fun negativeCardioTargetsAreInvalid() {
        val bad = RoutineDraft("R", listOf(ExerciseDraft(null, "Run", 1, 0, 0.0, ExerciseKind.CARDIO, -1, 0.0)))
        assertEquals(listOf("Time can't be negative."), bad.problems())
        val badDistance = RoutineDraft("R", listOf(ExerciseDraft(null, "Run", 1, 0, 0.0, ExerciseKind.CARDIO, 0, -0.5)))
        assertEquals(listOf("Distance can't be negative."), badDistance.problems())
    }
}
