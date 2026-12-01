package dev.workout.domain

import dev.workout.domain.model.Weight
import org.junit.Assert.assertEquals
import org.junit.Test

class WeightTest {
    @Test
    fun normalizeRoundsToHalfPoundAndClampsAtZero() {
        assertEquals(137.5, Weight.normalize(137.3), 0.0)
        assertEquals(137.0, Weight.normalize(137.2), 0.0)
        assertEquals(0.0, Weight.normalize(-5.0), 0.0)
        assertEquals(0.0, Weight.normalize(Double.NaN), 0.0)
    }

    @Test
    fun formatDropsTrailingZero() {
        assertEquals("135 lb", Weight.format(135.0))
        assertEquals("132.5 lb", Weight.format(132.5))
        assertEquals("0", Weight.formatNumber(0.0))
    }
}
