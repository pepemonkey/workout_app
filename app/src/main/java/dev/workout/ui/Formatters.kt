package dev.workout.ui

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Date and time display. Always formats in the zone the session happened in. */
object Formatters {
    private val dateTime = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
    private val date = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
    private val longDate = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)
    private val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)

    fun dateTime(instant: Instant, zoneId: ZoneId): String = dateTime.format(instant.atZone(zoneId))

    fun date(value: ZonedDateTime): String = date.format(value)

    fun longDate(value: ZonedDateTime): String = longDate.format(value)

    fun time(value: ZonedDateTime): String = time.format(value)
}
