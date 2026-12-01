package dev.workout.wear

import dev.workout.domain.model.Exercise
import dev.workout.domain.model.ExerciseKind
import dev.workout.domain.model.Routine
import dev.workout.domain.model.Session
import dev.workout.domain.model.SessionExercise
import dev.workout.domain.model.SessionStatus
import dev.workout.domain.model.SessionSet
import dev.workout.wear.protocol.WatchNextTarget
import dev.workout.wear.protocol.WatchRoutine
import dev.workout.wear.protocol.WatchSessionExercise
import dev.workout.wear.protocol.WatchSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class WatchStateMapperTest {

    @Test
    fun mapsRoutinesInOrderWithExerciseCount() {
        val push = routine("r1", "Push Day", exercises = listOf(exercise("e1"), exercise("e2"), exercise("e3")))
        val legs = routine("r2", "Leg Day", exercises = listOf(exercise("e4")))

        val state = buildWatchState(listOf(push, legs), session = null)

        assertEquals(
            listOf(
                WatchRoutine(id = "r1", name = "Push Day", exerciseCount = 3),
                WatchRoutine(id = "r2", name = "Leg Day", exerciseCount = 1),
            ),
            state.routines,
        )
        assertNull(state.session)
    }

    @Test
    fun mapsSessionSetsFieldByField() {
        val ex = exercise("e1", targetSets = 2, targetReps = 8, targetWeight = 135.0)
        val sessionExercise = sessionExercise(
            "se1",
            "e1",
            "Bench Press",
            sets = listOf(
                SessionSet(
                    id = "set1", sessionExerciseId = "se1", setNumber = 1, completed = true,
                    reps = 10, weight = 135.0, targetReps = 8, targetWeight = 135.0,
                ),
                SessionSet(
                    id = "set2", sessionExerciseId = "se1", setNumber = 2, completed = false,
                    reps = null, weight = null, targetReps = 8, targetWeight = 135.0,
                ),
            ),
        )
        val r = routine("r1", "Push Day", exercises = listOf(ex))

        val session = buildWatchState(listOf(r), session(routine = r, exercises = listOf(sessionExercise))).session!!

        assertEquals("s1", session.id)
        assertEquals("r1", session.routineId)
        assertEquals("Push Day", session.routineName)
        val mapped = session.exercises.single()
        assertEquals("se1", mapped.id)
        assertEquals("e1", mapped.exerciseId)
        assertEquals("Bench Press", mapped.name)
        assertEquals(ExerciseKind.WEIGHTS, mapped.kind)
        assertEquals(
            listOf(
                WatchSet(
                    id = "set1", setNumber = 1, completed = true,
                    targetReps = 8, targetWeight = 135.0, reps = 10, weight = 135.0,
                ),
                WatchSet(
                    id = "set2", setNumber = 2, completed = false,
                    targetReps = 8, targetWeight = 135.0, reps = null, weight = null,
                ),
            ),
            mapped.sets,
        )
    }

    @Test
    fun weightsNextUsesLastCheckedSet() {
        val ex = exercise("e1", targetSets = 3, targetReps = 10, targetWeight = 135.0)
        val sessionExercise = sessionExercise(
            "se1", "e1", "Bench Press",
            sets = listOf(
                weightsLogged(set = 1, completed = true, reps = 10, weight = 135.0),
                weightsLogged(set = 2, completed = true, reps = 8, weight = 140.0),
                weightsLogged(set = 3, completed = false, reps = 12, weight = 150.0),
            ),
        )

        val next = nextFor(ex, sessionExercise)!!

        assertEquals("e1", next.exerciseId)
        // Sets never follow what was logged; reps/weight follow the last checked set (#2).
        assertEquals(3, next.sets)
        assertEquals(8, next.reps)
        assertEquals(140.0, next.weight, 0.0)
    }

    @Test
    fun weightsNextFallsBackToTargetWhenNothingChecked() {
        val ex = exercise("e1", targetSets = 4, targetReps = 6, targetWeight = 205.0)
        val sessionExercise = sessionExercise(
            "se1", "e1", "Squat",
            sets = listOf(
                weightsLogged(set = 1, completed = false, reps = null, weight = null),
                weightsLogged(set = 2, completed = false, reps = 5, weight = 215.0),
            ),
        )

        val next = nextFor(ex, sessionExercise)!!

        assertEquals(4, next.sets)
        assertEquals(6, next.reps)
        assertEquals(205.0, next.weight, 0.0)
    }

    @Test
    fun weightsNextKeepsTargetForNullLoggedValue() {
        val ex = exercise("e1", targetSets = 3, targetReps = 10, targetWeight = 135.0)
        val sessionExercise = sessionExercise(
            "se1", "e1", "Bench Press",
            sets = listOf(weightsLogged(set = 1, completed = true, reps = 9, weight = null)),
        )

        val next = nextFor(ex, sessionExercise)!!

        assertEquals(9, next.reps)
        assertEquals(135.0, next.weight, 0.0)
    }

    @Test
    fun cardioNextUsesLoggedValues() {
        val ex = exercise(
            "e1", kind = ExerciseKind.CARDIO, targetSets = 1, targetReps = 0, targetWeight = 0.0,
            targetDurationSec = 1800, targetDistance = 3.0, targetIncline = 2.0,
        )
        val sessionExercise = sessionExercise(
            "se1", "e1", "Treadmill", kind = ExerciseKind.CARDIO,
            sets = listOf(
                SessionSet(
                    id = "set1", sessionExerciseId = "se1", setNumber = 1, completed = true,
                    reps = null, weight = null, targetReps = 0, targetWeight = 0.0,
                    targetDurationSec = 1800, durationSec = 2100,
                    targetDistance = 3.0, distance = 3.5,
                    targetIncline = 2.0, incline = null,
                ),
            ),
        )

        val next = nextFor(ex, sessionExercise)!!

        assertEquals(1, next.sets)
        assertEquals(2100, next.durationSec)
        assertEquals(3.5, next.distance, 0.0)
        // Incline wasn't logged, so it stays at the current target.
        assertEquals(2.0, next.incline, 0.0)
    }

    @Test
    fun swimNextUsesCountAndInterval() {
        val ex = exercise(
            "e1", kind = ExerciseKind.SWIM, targetSets = 1, targetReps = 10, targetWeight = 0.0,
            targetIntervalSec = 100, targetYards = 100,
        )
        val sessionExercise = sessionExercise(
            "se1", "e1", "200s", kind = ExerciseKind.SWIM,
            sets = listOf(
                SessionSet(
                    id = "set1", sessionExerciseId = "se1", setNumber = 1, completed = true,
                    reps = 12, weight = null, targetReps = 10, targetWeight = 0.0,
                    targetIntervalSec = 100, intervalSec = 95, targetYards = 100,
                ),
            ),
        )

        val next = nextFor(ex, sessionExercise)!!

        assertEquals(12, next.reps)
        assertEquals(95, next.intervalSec)
        // Yards are never taken from the log.
        assertEquals(100, next.yards)
        assertEquals(1, next.sets)
    }

    @Test
    fun nextIsNullWhenExerciseLeftRoutine() {
        val ex = exercise("e1")
        val r = routine("r1", "Push Day", exercises = listOf(ex))
        // Snapshotted from an exercise that has since been deleted from the routine.
        val stale = sessionExercise("se1", "gone", "Old Exercise")

        val mapped = exerciseIn(r, stale)

        assertNull(mapped.next)
        // The row itself still shows, from its snapshot.
        assertEquals("Old Exercise", mapped.name)
        assertEquals("gone", mapped.exerciseId)
    }

    @Test
    fun nextIsNullWhenRoutineMissing() {
        val r = routine("r1", "Push Day", exercises = listOf(exercise("e1")))
        val session = session(
            routine = r.copy(id = "deleted-routine"),
            exercises = listOf(sessionExercise("se1", "e1", "Bench Press"), sessionExercise("se2", "e2", "Row")),
        )

        val state = buildWatchState(listOf(r), session)

        assertEquals(2, state.session!!.exercises.size)
        assertTrue(state.session!!.exercises.all { it.next == null })
    }

    /** Runs [sessionExercise] against [current] through [buildWatchState] and returns its next target. */
    private fun nextFor(current: Exercise, sessionExercise: SessionExercise): WatchNextTarget? =
        exerciseIn(routine("r1", "Push Day", exercises = listOf(current)), sessionExercise).next

    private fun exerciseIn(r: Routine, sessionExercise: SessionExercise): WatchSessionExercise {
        val state = buildWatchState(listOf(r), session(routine = r, exercises = listOf(sessionExercise)))
        return state.session!!.exercises.single()
    }

    private fun routine(id: String, name: String, exercises: List<Exercise>) =
        Routine(id = id, name = name, sortOrder = 0, exercises = exercises)

    private fun session(routine: Routine, exercises: List<SessionExercise>) = Session(
        id = "s1",
        routineId = routine.id,
        routineName = routine.name,
        status = SessionStatus.IN_PROGRESS,
        startedAt = Instant.EPOCH,
        completedAt = null,
        zoneId = ZoneId.of("UTC"),
        notes = null,
        exercises = exercises,
    )

    private fun exercise(
        id: String,
        name: String = "Bench Press",
        kind: ExerciseKind = ExerciseKind.WEIGHTS,
        targetSets: Int = 3,
        targetReps: Int = 10,
        targetWeight: Double = 135.0,
        targetDurationSec: Int = 0,
        targetDistance: Double = 0.0,
        targetIncline: Double = 0.0,
        targetIntervalSec: Int = 0,
        targetYards: Int = 0,
    ) = Exercise(
        id = id,
        routineId = "r1",
        name = name,
        sortOrder = 0,
        targetSets = targetSets,
        targetReps = targetReps,
        targetWeight = targetWeight,
        kind = kind,
        targetDurationSec = targetDurationSec,
        targetDistance = targetDistance,
        targetIncline = targetIncline,
        targetIntervalSec = targetIntervalSec,
        targetYards = targetYards,
    )

    private fun sessionExercise(
        id: String,
        exerciseId: String,
        exerciseName: String,
        kind: ExerciseKind = ExerciseKind.WEIGHTS,
        sets: List<SessionSet> = emptyList(),
    ) = SessionExercise(
        id = id,
        sessionId = "s1",
        exerciseId = exerciseId,
        exerciseName = exerciseName,
        sortOrder = 0,
        sets = sets,
        kind = kind,
    )

    private fun weightsLogged(set: Int, completed: Boolean, reps: Int?, weight: Double?) = SessionSet(
        id = "set$set",
        sessionExerciseId = "se1",
        setNumber = set,
        completed = completed,
        reps = reps,
        weight = weight,
        targetReps = 10,
        targetWeight = 135.0,
    )
}
