package dev.workout.domain

import dev.workout.domain.model.Cardio
import dev.workout.domain.model.Swim
import org.junit.Assert.assertEquals
import org.junit.Test

class SwimTest {

    @Test
    fun formatsTarget() {
        assertEquals("10 × 100 yd @ 1:40", Swim.formatTarget(10, 100, 100))
        assertEquals("10 @ 1:40", Swim.formatTarget(10, 0, 100))
        assertEquals("4 × 50 yd", Swim.formatTarget(4, 50, 0))
        assertEquals("4", Swim.formatTarget(4, 0, 0))
    }

    @Test
    fun formatsIntervalLikeCardioTime() {
        assertEquals("1:40", Swim.formatInterval(100))
        assertEquals("1:05", Swim.formatInterval(65))
        assertEquals("0:00", Swim.formatInterval(-10))
    }

    @Test
    fun normalizeYardsClampsAtZero() {
        assertEquals(0, Swim.normalizeYards(-25))
        assertEquals(75, Swim.normalizeYards(75))
        assertEquals(0, Swim.normalizeYards(0))
    }

    @Test
    fun formatsYardsWithUnit() {
        assertEquals("100 yd", Swim.formatYardsWithUnit(100))
        assertEquals("0 yd", Swim.formatYardsWithUnit(0))
    }

    @Test
    fun stepperSteps() {
        assertEquals(25, Swim.YARDS_STEP)
        assertEquals(5, Swim.INTERVAL_STEP_SEC)
    }

    @Test
    fun intervalTextRoundTripsThroughCardioParsing() {
        assertEquals(100, Cardio.parseTime("1:40"))
        assertEquals("1:40", Cardio.formatTimeField(100))
        listOf(0, 100, 125, 600).forEach {
            assertEquals(it, Cardio.parseTime(Cardio.formatTimeField(it)))
        }
    }
}
