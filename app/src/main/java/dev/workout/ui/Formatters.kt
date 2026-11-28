package dev.workout.ui

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Date and time display. Always formats in the zone the session happened in. */
object Formatters {
    private val dateTime = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
    private val date = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)

    fun dateTime(instant: Instant, zoneId: ZoneId): String = dateTime.format(instant.atZone(zoneId))

    fun date(instant: Instant, zoneId: ZoneId): String = date.format(instant.atZone(zoneId))
}
