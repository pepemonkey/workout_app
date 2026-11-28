package dev.workout.ui

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class LastDoneTest {
    private val chicago = ZoneId.of("America/Chicago")

    // 2026-11-28 10:00 in Chicago.
    private val now = Instant.parse("2026-11-28T16:00:00Z")

    @Test
    fun neverDone() {
        assertEquals("Not done yet", LastDone.label(null, now, chicago))
    }

    @Test
    fun today() {
        assertEquals("Last done: today", LastDone.label(Instant.parse("2026-11-28T06:30:00Z"), now, chicago))
    }

    @Test
    fun yesterday() {
        assertEquals("Last done: yesterday", LastDone.label(Instant.parse("2026-11-27T15:00:00Z"), now, chicago))
    }

    @Test
    fun daysAgo() {
        assertEquals("Last done: 2 days ago", LastDone.label(Instant.parse("2026-11-26T15:00:00Z"), now, chicago))
        assertEquals("Last done: 6 days ago", LastDone.label(Instant.parse("2026-11-22T15:00:00Z"), now, chicago))
    }

    @Test
    fun aWeekOrMoreShowsTheDate() {
        val then = Instant.parse("2026-11-21T15:00:00Z")
        assertEquals(
            "Last done: ${Formatters.date(then.atZone(chicago))}",
            LastDone.label(then, now, chicago),
        )
    }

    @Test
    fun usesCalendarDatesInTheGivenZone() {
        // 05:00 UTC on the 28th is 23:00 on the 27th in Chicago: yesterday there, today in UTC.
        val lateEvening = Instant.parse("2026-11-28T05:00:00Z")
        assertEquals("Last done: yesterday", LastDone.label(lateEvening, now, chicago))
        assertEquals("Last done: today", LastDone.label(lateEvening, now, ZoneId.of("UTC")))
    }
}
