package dev.workout.domain.model

/**
 * Swim count (reps), yards per rep (whole yards) and interval (whole seconds). Rounding and
 * formatting live here; interval text reuses [Cardio.parseTime] and [Cardio.formatTimeField], which
 * round-trip while typing.
 */
object Swim {
    /** Yards stepper increment. */
    const val YARDS_STEP: Int = 25

    /** Interval stepper increment, in seconds. */
    const val INTERVAL_STEP_SEC: Int = 5

    /** Clamps at zero. */
    fun normalizeYards(yards: Int): Int = yards.coerceAtLeast(0)

    /** "100 yd". */
    fun formatYardsWithUnit(yards: Int): String = "${normalizeYards(yards)} yd"

    /** "1:40" — same as [Cardio.formatTime]. */
    fun formatInterval(seconds: Int): String = Cardio.formatTime(seconds)

    /**
     * "10 × 100 yd @ 1:40". Zero yards is left out ("10 @ 1:40"); a zero interval is left out
     * ("10 × 100 yd"); both zero gives "10".
     */
    fun formatTarget(count: Int, yards: Int, intervalSec: Int): String =
        "$count" +
            (yards.takeIf { it > 0 }?.let { " × ${formatYardsWithUnit(it)}" } ?: "") +
            (intervalSec.takeIf { it > 0 }?.let { " @ ${formatInterval(it)}" } ?: "")
}
