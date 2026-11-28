package dev.workout.domain

import dev.workout.domain.model.Exercise
import dev.workout.domain.model.NextTarget
import dev.workout.domain.model.SessionExercise
import dev.workout.domain.model.SessionSet
import dev.workout.domain.model.defaultNextTarget
import org.junit.Assert.assertEquals
import org.junit.Test

/** Finish defaults: "Next time" from the checked sets. */
class NextTargetsTest {

    private val current = Exercise(
        id = "ex",
        routineId = "r",
        name = "Bench press",
        sortOrder = 0,
        targetSets = 3,
        targetReps = 8,
        targetWeight = 135.0,
    )

    private fun set(n: Int, reps: Int, weight: Double, completed: Boolean) =
        SessionSet("s$n", "se", n, reps, weight, completed)

    private fun exercise(vararg sets: SessionSet) =
        SessionExercise("se", "session", "ex", "Bench press", 0, sets.toList())

    @Test
    fun setsIsCheckedCountAndRepsWeightComeFromLastCheckedSet() {
        val result = defaultNextTarget(
            exercise(
                set(1, 8, 135.0, completed = true),
                set(2, 7, 140.0, completed = true),
                set(3, 6, 145.0, completed = false), // unchecked, ignored even though it's last
            ),
            current,
        )
        assertEquals(NextTarget("ex", sets = 2, reps = 7, weight = 140.0), result)
    }

    @Test
    fun allCheckedIncludingAddedSets() {
        val result = defaultNextTarget(
            exercise(
                set(1, 8, 135.0, true),
                set(2, 8, 135.0, true),
                set(3, 8, 135.0, true),
                set(4, 6, 140.0, true),
            ),
            current,
        )
        assertEquals(NextTarget("ex", sets = 4, reps = 6, weight = 140.0), result)
    }

    @Test
    fun lastCheckedIsBySetNumberNotListOrder() {
        val result = defaultNextTarget(
            exercise(set(3, 5, 150.0, true), set(1, 8, 135.0, true)),
            current,
        )
        assertEquals(NextTarget("ex", sets = 2, reps = 5, weight = 150.0), result)
    }

    @Test
    fun noCheckedSetsKeepsCurrentTargets() {
        val result = defaultNextTarget(
            exercise(set(1, 2, 300.0, false), set(2, 2, 300.0, false)),
            current,
        )
        assertEquals(NextTarget("ex", sets = 3, reps = 8, weight = 135.0), result)
    }

    @Test
    fun noSetsAtAllKeepsCurrentTargets() {
        assertEquals(NextTarget("ex", 3, 8, 135.0), defaultNextTarget(exercise(), current))
    }
}
