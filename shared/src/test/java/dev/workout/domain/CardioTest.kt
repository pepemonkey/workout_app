package dev.workout.domain

import dev.workout.domain.model.Cardio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CardioTest {

    @Test
    fun parsesMinutesAndMinutesSeconds() {
        assertEquals(30 * 60, Cardio.parseTime("30"))
        assertEquals(30 * 60 + 15, Cardio.parseTime("30:15"))
        assertEquals(0, Cardio.parseTime("0"))
        assertEquals(5, Cardio.parseTime("0:05"))
        assertEquals(3600 + 5 * 60, Cardio.parseTime("1:05:00"))
        assertEquals(30 * 60, Cardio.parseTime(" 30 "))
    }

    @Test
    fun rejectsInvalidTime() {
        listOf("", "abc", "-5", "30:", ":15", "30:60", "1:60:00", "1:00:75", "3.5", "1:2:3:4", "30:1a", "30:1", "30:015")
            .forEach { assertNull("'$it' should not parse", Cardio.parseTime(it)) }
    }

    @Test
    fun formatsTime() {
        assertEquals("30:00", Cardio.formatTime(1800))
        assertEquals("28:05", Cardio.formatTime(28 * 60 + 5))
        assertEquals("75:30", Cardio.formatTime(75 * 60 + 30))
        assertEquals("0:00", Cardio.formatTime(-10))
    }

    @Test
    fun formattedTimeParsesBack() {
        listOf(0, 59, 60, 1815, 4530).forEach {
            assertEquals(it, Cardio.parseTime(Cardio.formatTime(it)))
            assertEquals(it, Cardio.parseTime(Cardio.formatTimeField(it)))
        }
    }

    @Test
    fun timeFieldShowsWholeMinutesWithoutSeconds() {
        assertEquals("30", Cardio.formatTimeField(1800))
        assertEquals("0", Cardio.formatTimeField(0))
        assertEquals("28:05", Cardio.formatTimeField(28 * 60 + 5))
    }

    @Test
    fun roundsDistanceToHundredths() {
        assertEquals(3.11, Cardio.normalizeDistance(3.106), 0.0)
        assertEquals(3.1, Cardio.normalizeDistance(3.104), 0.0)
        assertEquals(0.0, Cardio.normalizeDistance(-1.0), 0.0)
        assertEquals(0.0, Cardio.normalizeDistance(Double.NaN), 0.0)
    }

    @Test
    fun formatsDistance() {
        assertEquals("3", Cardio.formatDistance(3.0))
        assertEquals("3.1", Cardio.formatDistance(3.10))
        assertEquals("13.11", Cardio.formatDistance(13.109))
        assertEquals("0", Cardio.formatDistance(0.0))
        assertEquals("3.1 mi", Cardio.formatDistanceWithUnit(3.1))
    }
}
