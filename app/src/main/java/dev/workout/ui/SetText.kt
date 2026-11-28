package dev.workout.ui

import dev.workout.domain.model.SessionSet
import dev.workout.domain.model.Weight

/** Text for a set's target and logged values. */
object SetText {
    /** "8 × 135". */
    fun target(set: SessionSet): String = "${set.targetReps} × ${Weight.formatNumber(set.targetWeight)}"

    /** "7 × 135", or "—" if nothing was logged. A half-logged set shows "—" for the missing part. */
    fun did(set: SessionSet): String =
        if (set.reps == null && set.weight == null) {
            "—"
        } else {
            "${set.reps ?: "—"} × ${set.weight?.let(Weight::formatNumber) ?: "—"}"
        }

    /** "7 × 135 (target 8 × 135)", or "— (target 8 × 135)" if nothing was logged. */
    fun didWithTarget(set: SessionSet): String = "${did(set)} (target ${target(set)})"
}
