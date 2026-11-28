package dev.workout.ui

import dev.workout.domain.model.ExerciseKind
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
}
