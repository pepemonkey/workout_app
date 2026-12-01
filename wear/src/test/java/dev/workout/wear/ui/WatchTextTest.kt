package dev.workout.wear.ui

import dev.workout.domain.model.ExerciseKind
import dev.workout.wear.testing.cardioExercise
import dev.workout.wear.testing.cardioSet
import dev.workout.wear.testing.swimExercise
import dev.workout.wear.testing.swimSet
import dev.workout.wear.testing.weightsExercise
import dev.workout.wear.testing.weightsSet
import org.junit.Assert.assertEquals
import org.junit.Test

/** The watch must show the same text the phone shows for the same set. */
class WatchTextTest {

    @Test
    fun weightsTarget() {
        assertEquals("10 × 135", WatchText.target(weightsSet("s1"), ExerciseKind.WEIGHTS))
    }

    @Test
    fun weightsTargetKeepsHalfPounds() {
        val set = weightsSet("s1", targetReps = 8, targetWeight = 132.5)
        assertEquals("8 × 132.5", WatchText.target(set, ExerciseKind.WEIGHTS))
    }

    @Test
    fun cardioTargetLeavesOutZeroDistanceAndIncline() {
        val set = cardioSet("s1", targetDurationSec = 1800, targetDistance = 0.0, targetIncline = 0.0)
        assertEquals("30:00", WatchText.target(set, ExerciseKind.CARDIO))
    }

    @Test
    fun cardioTargetWithDistanceAndIncline() {
        val set = cardioSet("s1", targetDurationSec = 1800, targetDistance = 3.0, targetIncline = 2.0)
        assertEquals("30:00 · 3 mi · 2% incline", WatchText.target(set, ExerciseKind.CARDIO))
    }

    @Test
    fun swimTarget() {
        val set = swimSet("s1", targetReps = 10, targetYards = 100, targetIntervalSec = 100)
        assertEquals("10 × 100 yd @ 1:40", WatchText.target(set, ExerciseKind.SWIM))
    }

    @Test
    fun loggedPrefersTheLoggedValuePerField() {
        val weights = weightsSet("s1", targetReps = 10, targetWeight = 135.0, reps = 8, weight = null)
        assertEquals("8 × 135", WatchText.logged(weights, ExerciseKind.WEIGHTS))

        val bothLogged = weightsSet("s1", reps = 7, weight = 140.0)
        assertEquals("7 × 140", WatchText.logged(bothLogged, ExerciseKind.WEIGHTS))
    }

    @Test
    fun loggedForCardioAndSwimFallsBackFieldByField() {
        val cardio = cardioSet(
            "s1",
            targetDurationSec = 1800,
            targetDistance = 3.0,
            targetIncline = 0.0,
            durationSec = 1710,
            distance = null,
            incline = 2.5,
        )
        assertEquals("28:30 · 3 mi · 2.5% incline", WatchText.logged(cardio, ExerciseKind.CARDIO))

        val swim = swimSet("s1", targetReps = 10, targetYards = 100, targetIntervalSec = 100, reps = 9)
        assertEquals("9 × 100 yd @ 1:40", WatchText.logged(swim, ExerciseKind.SWIM))
    }

    @Test
    fun exerciseTargetCountsSetsForWeights() {
        val exercise = weightsExercise(id = "ex1")
        assertEquals("3 × 10 × 135 lb", WatchText.exerciseTarget(exercise))
    }

    @Test
    fun exerciseTargetIsPlainForOtherKinds() {
        val exercise = cardioExercise(
            id = "ex2",
            sets = listOf(
                cardioSet("ex2-set1", targetDurationSec = 1800, targetDistance = 3.0, targetIncline = 2.0),
                cardioSet("ex2-set2", setNumber = 2, targetDurationSec = 1800, targetDistance = 3.0, targetIncline = 2.0),
            ),
        )
        assertEquals("30:00 · 3 mi · 2% incline", WatchText.exerciseTarget(exercise))
    }

    @Test
    fun exerciseTargetIsEmptyWhenTargetsDiffer() {
        val exercise = weightsExercise(
            id = "ex1",
            sets = listOf(
                weightsSet("ex1-set1", targetReps = 10, targetWeight = 135.0),
                weightsSet("ex1-set2", setNumber = 2, targetReps = 8, targetWeight = 135.0),
            ),
        )
        assertEquals("", WatchText.exerciseTarget(exercise))
    }

    @Test
    fun exerciseTargetIsEmptyWithoutSets() {
        assertEquals("", WatchText.exerciseTarget(swimExercise(id = "ex3", sets = emptyList())))
    }
}
