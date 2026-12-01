package dev.workout.domain.model

import kotlin.math.roundToLong

/** Weight is always pounds in v0. All weight rounding and formatting lives here. */
object Weight {
    /** Stepper increment, in pounds. */
    const val STEP: Double = 5.0

    /** Rounds to the nearest 0.5 lb and clamps at zero. */
    fun normalize(pounds: Double): Double =
        if (pounds.isNaN() || pounds <= 0.0) 0.0 else (pounds * 2).roundToLong() / 2.0

    /** "135" or "132.5", without a unit. */
    fun formatNumber(pounds: Double): String {
        val n = normalize(pounds)
        return if (n % 1.0 == 0.0) n.toLong().toString() else n.toString()
    }

    /** "135 lb". */
    fun format(pounds: Double): String = "${formatNumber(pounds)} lb"
}
