package dev.workout.ui

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** The "Last done" line on a routine card. */
object LastDone {
    const val NEVER = "Not done yet"

    /** Compares calendar dates in [zone] (the device's zone, from the injected Clock). */
    fun label(lastCompletedAt: Instant?, now: Instant, zone: ZoneId): String {
        if (lastCompletedAt == null) return NEVER
        val then = lastCompletedAt.atZone(zone)
        val days = ChronoUnit.DAYS.between(then.toLocalDate(), now.atZone(zone).toLocalDate())
        return when {
            days <= 0L -> "Last done: today"
            days == 1L -> "Last done: yesterday"
            days < 7L -> "Last done: $days days ago"
            else -> "Last done: ${Formatters.date(then)}"
        }
    }

    /** Weeks run Sunday to Saturday. */
    val WEEK_START: DayOfWeek = DayOfWeek.SUNDAY

    /** True if [lastCompletedAt] falls in the current Sunday-to-Saturday week, by calendar date in [zone]. */
    fun isThisWeek(lastCompletedAt: Instant?, now: Instant, zone: ZoneId): Boolean {
        if (lastCompletedAt == null) return false
        val today = now.atZone(zone).toLocalDate()
        val weekStart = today.with(TemporalAdjusters.previousOrSame(WEEK_START))
        val then = lastCompletedAt.atZone(zone).toLocalDate()
        return !then.isBefore(weekStart) && !then.isAfter(today)
    }
}
