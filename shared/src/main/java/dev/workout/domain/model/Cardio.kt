package dev.workout.domain.model

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Weights: sets × reps × weight. Cardio: one entry of time, distance and incline. Swim: one entry of
 * count × yards @ interval.
 */
enum class ExerciseKind { WEIGHTS, CARDIO, SWIM }

/**
 * Cardio time (whole seconds), distance (miles) and incline (percent). All parsing, rounding and
 * formatting lives here.
 */
object Cardio {
    /** Time stepper increment: one minute. */
    const val TIME_STEP_SEC: Int = 60

    /** Distance stepper increment, in miles. */
    const val DISTANCE_STEP: Double = 0.1

    /** "30:00", "28:05", "75:30". Minutes aren't wrapped into hours. */
    fun formatTime(seconds: Int): String {
        val s = seconds.coerceAtLeast(0)
        return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
    }

    /**
     * The text for an editable time field: "30" for whole minutes, "28:05" otherwise. It parses back
     * to the same value, so a field that saves as you type doesn't rewrite what you typed.
     */
    fun formatTimeField(seconds: Int): String {
        val s = seconds.coerceAtLeast(0)
        return if (s % 60 == 0) "${s / 60}" else formatTime(s)
    }

    /**
     * "30" is 30 minutes, "30:15" is 30 minutes 15 seconds, "1:05:00" is 1 hour 5 minutes. Parts after
     * the first must be two digits under 60. Returns null for anything else.
     */
    fun parseTime(text: String): Int? {
        val parts = text.trim().split(":")
        if (parts.size > 3) return null
        if (parts.any { it.isEmpty() || !it.all(Char::isDigit) }) return null
        if (parts[0].length > 4 || parts.drop(1).any { it.length != 2 }) return null
        val numbers = parts.map { it.toInt() }
        return when (numbers.size) {
            1 -> numbers[0] * 60
            2 -> if (numbers[1] < 60) numbers[0] * 60 + numbers[1] else null
            else -> if (numbers[1] < 60 && numbers[2] < 60) numbers[0] * 3600 + numbers[1] * 60 + numbers[2] else null
        }
    }

    /** Rounds to the nearest 0.01 mile and clamps at zero. */
    fun normalizeDistance(miles: Double): Double =
        if (miles.isNaN() || miles.isInfinite() || miles <= 0.0) {
            0.0
        } else {
            BigDecimal.valueOf(miles).setScale(2, RoundingMode.HALF_UP).toDouble()
        }

    /** "3", "3.1", "13.11", without a unit. */
    fun formatDistance(miles: Double): String =
        BigDecimal.valueOf(normalizeDistance(miles)).stripTrailingZeros().toPlainString()

    /** Incline stepper increment, in percent. */
    const val INCLINE_STEP: Double = 0.5

    /** Rounds to the nearest 0.5% and clamps at zero. */
    fun normalizeIncline(percent: Double): Double =
        if (percent.isNaN() || percent.isInfinite() || percent <= 0.0) 0.0 else Math.round(percent * 2) / 2.0

    /** "2", "2.5", without a unit. */
    fun formatIncline(percent: Double): String =
        BigDecimal.valueOf(normalizeIncline(percent)).stripTrailingZeros().toPlainString()

    /** "2.5% incline". */
    fun formatInclineWithUnit(percent: Double): String = "${formatIncline(percent)}% incline"

    /** "3.1 mi". */
    fun formatDistanceWithUnit(miles: Double): String = "${formatDistance(miles)} mi"
}
