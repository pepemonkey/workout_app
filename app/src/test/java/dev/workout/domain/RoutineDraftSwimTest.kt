package dev.workout.domain

import dev.workout.domain.model.ExerciseDraft
import dev.workout.domain.model.ExerciseKind
import dev.workout.domain.model.RoutineDraft
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutineDraftSwimTest {

    private fun draft(intervalSec: Int = 0, yards: Int = 0) = RoutineDraft(
        "Swim",
        listOf(ExerciseDraft(null, "Freestyle", 1, 10, 0.0, ExerciseKind.SWIM, targetIntervalSec = intervalSec, targetYards = yards)),
    )

    @Test
    fun negativeIntervalIsInvalid() {
        val problems = draft(intervalSec = -5).problems()
        assertTrue(problems.contains("Interval can't be negative."))
        assertFalse(problems.contains("Yards can't be negative."))
    }

    @Test
    fun negativeYardsIsInvalid() {
        val problems = draft(yards = -25).problems()
        assertTrue(problems.contains("Yards can't be negative."))
        assertFalse(problems.contains("Interval can't be negative."))
    }

    @Test
    fun swimDraftWithZeroSwimValuesIsValid() {
        assertTrue(draft().isValid)
    }
}
