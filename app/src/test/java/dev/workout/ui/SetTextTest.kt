package dev.workout.ui

import dev.workout.domain.model.ExerciseKind
import dev.workout.domain.model.SessionExercise
import dev.workout.domain.model.SessionSet
import org.junit.Assert.assertEquals
import org.junit.Test

class SetTextTest {
    private val cardio = SessionSet(
        id = "s",
        sessionExerciseId = "se",
        setNumber = 1,
        reps = null,
        weight = null,
        targetReps = 0,
        targetWeight = 0.0,
        completed = false,
        targetDurationSec = 30 * 60,
        targetDistance = 3.0,
    )

    private val swim = cardio.copy(
        targetReps = 10,
        targetDurationSec = 0,
        targetDistance = 0.0,
        targetYards = 100,
        targetIntervalSec = 100,
    )

    @Test
    fun cardioTargetAndDid() {
        assertEquals("30:00 · 3 mi", SetText.target(cardio, ExerciseKind.CARDIO))
        assertEquals("—", SetText.did(cardio, ExerciseKind.CARDIO))
        assertEquals(
            "28:30 · 3.1 mi (target 30:00 · 3 mi)",
            SetText.didWithTarget(cardio.copy(durationSec = 28 * 60 + 30, distance = 3.1), ExerciseKind.CARDIO),
        )
        assertEquals("25:00 · — mi", SetText.did(cardio.copy(durationSec = 25 * 60), ExerciseKind.CARDIO))
    }

    @Test
    fun cardioTargetWithoutDistanceShowsOnlyTime() {
        assertEquals("30:00", SetText.target(cardio.copy(targetDistance = 0.0), ExerciseKind.CARDIO))
    }

    @Test
    fun weightsTextIsUnchanged() {
        val set = cardio.copy(targetReps = 8, targetWeight = 135.0, reps = 7, weight = 135.0)
        assertEquals("7 × 135 (target 8 × 135)", SetText.didWithTarget(set))
    }

    @Test
    fun swimTargetIsCountYardsAndInterval() {
        assertEquals("10 × 100 yd @ 1:40", SetText.target(swim, ExerciseKind.SWIM))
        assertEquals("10 @ 1:40", SetText.target(swim.copy(targetYards = 0), ExerciseKind.SWIM))
        assertEquals("10 × 100 yd", SetText.target(swim.copy(targetIntervalSec = 0), ExerciseKind.SWIM))
    }

    @Test
    fun swimDidShowsMissingParts() {
        assertEquals("9 @ 1:45", SetText.did(swim.copy(reps = 9, intervalSec = 105), ExerciseKind.SWIM))
        assertEquals("—", SetText.did(swim, ExerciseKind.SWIM))
        assertEquals("9 @ —", SetText.did(swim.copy(reps = 9), ExerciseKind.SWIM))
        assertEquals("— @ 1:45", SetText.did(swim.copy(intervalSec = 105), ExerciseKind.SWIM))
    }

    @Test
    fun swimSharedTargetLabelHasNoPounds() {
        val exercise = SessionExercise("se", "session", "e", "Freestyle", 0, listOf(swim), ExerciseKind.SWIM)
        assertEquals("Target: 10 × 100 yd @ 1:40", SetText.sharedTargetLabel(exercise))
    }
}
