package dev.workout.data

import dev.workout.domain.model.ExerciseDraft
import dev.workout.domain.model.Routine
import dev.workout.domain.model.RoutineDraft
import dev.workout.domain.repository.RoutineInUseException
import dev.workout.testing.DatabaseTest
import dev.workout.testing.rawRow
import dev.workout.testing.rawRows
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RoutineRepositoryTest : DatabaseTest() {

    private fun draftOf(routine: Routine) = RoutineDraft(
        routine.name,
        routine.exercises.map { ExerciseDraft(it.id, it.name, it.targetSets, it.targetReps, it.targetWeight) },
    )

    private val pull = RoutineDraft(
        "Pull",
        listOf(
            ExerciseDraft(null, "Row", 3, 10, 115.0),
            ExerciseDraft(null, " Pull-up ", 4, 6, 0.0),
        ),
    )

    @Test
    fun createInsertsRoutineAndExercisesInOrder() = runTest {
        seed()
        clock.advanceMillis(1_000)

        val created = routineRepository.createRoutine(pull)

        assertEquals("Pull", created.name)
        assertEquals(2, created.sortOrder) // after Push (0) and Legs (1)
        assertEquals(listOf("Row", "Pull-up"), created.exercises.map { it.name }) // names trimmed
        assertEquals(listOf(0, 1), created.exercises.map { it.sortOrder })
        assertEquals(listOf(3, 4), created.exercises.map { it.targetSets })
        assertEquals(listOf(10, 6), created.exercises.map { it.targetReps })
        UUID.fromString(created.id)
        created.exercises.forEach { UUID.fromString(it.id) }
        (listOf(db.rawRow("routine", created.id)) + created.exercises.map { db.rawRow("exercise", it.id) })
            .forEach {
                assertEquals(clock.millis(), it.createdAt)
                assertEquals(clock.millis(), it.updatedAt)
                assertNull(it.deletedAt)
            }
        assertEquals(listOf("Push", "Legs", "Pull"), routineRepository.observeRoutines().first().map { it.name })
    }

    @Test
    fun newRoutineGoesAfterSoftDeletedOnes() = runTest {
        val (_, legs) = seed()
        routineRepository.deleteRoutine(legs.id)

        val created = routineRepository.createRoutine(pull)

        assertEquals(2, created.sortOrder)
    }

    @Test
    fun updateRenamesChangesTargetsReordersAddsAndRemoves() = runTest {
        val push = push()
        val (bench, ohp, incline, lateral, triceps) = push.exercises
        clock.advanceMillis(1_000)

        val updated = routineRepository.updateRoutine(
            push.id,
            RoutineDraft(
                "Push day",
                listOf(
                    ExerciseDraft(ohp.id, ohp.name, ohp.targetSets, ohp.targetReps, ohp.targetWeight), // moved up
                    ExerciseDraft(bench.id, "Barbell bench", 4, 6, 142.3), // renamed + new targets
                    ExerciseDraft(incline.id, incline.name, incline.targetSets, incline.targetReps, incline.targetWeight),
                    ExerciseDraft(null, "Dips", 3, 12, 0.0), // added
                    ExerciseDraft(triceps.id, triceps.name, triceps.targetSets, triceps.targetReps, triceps.targetWeight),
                    // lateral raise removed
                ),
            ),
        )

        assertEquals("Push day", updated.name)
        assertEquals(
            listOf("Overhead press", "Barbell bench", "Incline dumbbell press", "Dips", "Triceps pushdown"),
            updated.exercises.map { it.name },
        )
        // Edited exercises keep their ids.
        assertEquals(ohp.id, updated.exercises[0].id)
        assertEquals(bench.id, updated.exercises[1].id)
        with(updated.exercises[1]) {
            assertEquals(4, targetSets)
            assertEquals(6, targetReps)
            assertEquals(142.5, targetWeight, 0.0)
        }
        // The removed exercise is soft-deleted, not erased.
        val removed = db.rawRow("exercise", lateral.id)
        assertEquals(clock.millis(), removed.deletedAt)
        assertEquals(clock.millis(), removed.updatedAt)
        assertNull(db.routineDao().getExercise(lateral.id))
        // Changed rows got a new updatedAt; unchanged ones (same values and position) did not.
        assertEquals(clock.millis(), db.rawRow("routine", push.id).updatedAt)
        assertEquals(clock.millis(), db.rawRow("exercise", bench.id).updatedAt) // edited, 0 -> 1
        assertEquals(clock.millis(), db.rawRow("exercise", ohp.id).updatedAt) // moved, 1 -> 0
        assertTrue(db.rawRow("exercise", incline.id).updatedAt < clock.millis()) // still at 2
        assertTrue(db.rawRow("exercise", triceps.id).updatedAt < clock.millis()) // still at 4
        val dips = updated.exercises[3]
        assertEquals(clock.millis(), db.rawRow("exercise", dips.id).createdAt)
    }

    @Test
    fun updateWithNoChangesWritesNothing() = runTest {
        val push = push()
        clock.advanceMillis(1_000)

        routineRepository.updateRoutine(push.id, draftOf(push))

        (db.rawRows("routine") + db.rawRows("exercise")).forEach { assertTrue(it.updatedAt < clock.millis()) }
        assertEquals(push, routineRepository.getRoutine(push.id))
    }

    @Test
    fun updateRejectsExerciseFromAnotherRoutine() = runTest {
        val (push, legs) = seed()
        val draft = draftOf(push).let {
            it.copy(exercises = it.exercises + ExerciseDraft(legs.exercises[0].id, "Squat", 3, 5, 185.0))
        }

        assertTrue(runCatching { routineRepository.updateRoutine(push.id, draft) }.isFailure)
        assertEquals(push, routineRepository.getRoutine(push.id))
        assertEquals(legs, routineRepository.getRoutine(legs.id))
    }

    @Test
    fun deleteSoftDeletesRoutineAndExercises() = runTest {
        val (push, legs) = seed()
        clock.advanceMillis(1_000)

        routineRepository.deleteRoutine(push.id)

        assertNull(routineRepository.getRoutine(push.id))
        assertEquals(listOf(legs.id), routineRepository.observeRoutines().first().map { it.id })
        assertEquals(clock.millis(), db.rawRow("routine", push.id).deletedAt)
        push.exercises.forEach {
            assertEquals(clock.millis(), db.rawRow("exercise", it.id).deletedAt)
            assertNull(db.routineDao().getExercise(it.id))
        }
        // Legs is untouched.
        legs.exercises.forEach { assertNull(db.rawRow("exercise", it.id).deletedAt) }
    }

    @Test
    fun editsAndDeletesAreRejectedWhileRoutineHasWorkoutInProgress() = runTest {
        val (push, legs) = seed()
        sessionRepository.startSession(push.id)
        val renamed = draftOf(push).copy(name = "Renamed")

        assertTrue(runCatching { routineRepository.updateRoutine(push.id, renamed) }.exceptionOrNull() is RoutineInUseException)
        assertTrue(runCatching { routineRepository.deleteRoutine(push.id) }.exceptionOrNull() is RoutineInUseException)
        assertEquals(push, routineRepository.getRoutine(push.id))

        // Other routines can still be edited, and new ones created.
        routineRepository.updateRoutine(legs.id, draftOf(legs).copy(name = "Leg day"))
        assertEquals("Leg day", routineRepository.getRoutine(legs.id)!!.name)
        assertNotNull(routineRepository.createRoutine(pull))
    }

    @Test
    fun renamingDoesNotChangePastSessions() = runTest {
        val push = push()
        val session = sessionRepository.startSession(push.id)
        sessionRepository.finishSession(session.id, emptyList(), null)

        routineRepository.updateRoutine(
            push.id,
            draftOf(push).let { d ->
                d.copy(
                    name = "Chest",
                    exercises = d.exercises.mapIndexed { i, e -> if (i == 0) e.copy(name = "Bench") else e },
                )
            },
        )
        routineRepository.deleteRoutine(push.id)

        val summary = sessionRepository.observeCompletedSessions().first().single()
        assertEquals("Push", summary.routineName)
        val past = sessionRepository.getSession(session.id)!!
        assertEquals("Push", past.routineName)
        assertEquals("Bench press", past.exercises[0].exerciseName)
        assertEquals(15, past.totalSets)
    }

    @Test
    fun invalidDraftsAreRejectedWithoutWriting() = runTest {
        val push = push()
        val valid = draftOf(push)
        val invalid = listOf(
            valid.copy(name = "  "),
            valid.copy(exercises = emptyList()),
            valid.copy(exercises = valid.exercises.mapIndexed { i, e -> if (i == 0) e.copy(name = "") else e }),
            valid.copy(exercises = valid.exercises.mapIndexed { i, e -> if (i == 0) e.copy(targetSets = 0) else e }),
            valid.copy(exercises = valid.exercises.mapIndexed { i, e -> if (i == 0) e.copy(targetReps = -1) else e }),
            valid.copy(exercises = valid.exercises.mapIndexed { i, e -> if (i == 0) e.copy(targetWeight = -5.0) else e }),
        )
        invalid.forEach { draft ->
            assertFalse(draft.isValid)
            assertTrue(runCatching { routineRepository.updateRoutine(push.id, draft) }.isFailure)
            assertTrue(runCatching { routineRepository.createRoutine(draft) }.isFailure)
        }
        assertEquals(listOf(push.id, seed()[1].id), routineRepository.observeRoutines().first().map { it.id })
        assertEquals(push, routineRepository.getRoutine(push.id))
    }

    @Test
    fun deletingEveryRoutineDoesNotReseed() = runTest {
        seed().forEach { routineRepository.deleteRoutine(it.id) }

        assertFalse(seedLoader.seedIfNeeded())
        assertTrue(routineRepository.observeRoutines().first().isEmpty())
    }

    @Test
    fun sessionsStartFromEditedTargets() = runTest {
        val push = push()
        val draft = draftOf(push).let { d ->
            d.copy(exercises = d.exercises.mapIndexed { i, e -> if (i == 0) e.copy(targetSets = 5, targetReps = 5) else e })
        }
        routineRepository.updateRoutine(push.id, draft)

        val session = sessionRepository.startSession(push.id)

        assertEquals(5, session.exercises[0].sets.size)
        assertTrue(session.exercises[0].sets.all { it.targetReps == 5 })
    }
}
