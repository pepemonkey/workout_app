package dev.workout.ui

import dev.workout.domain.model.Cardio
import dev.workout.domain.model.ExerciseKind
import dev.workout.domain.model.SessionSet
import dev.workout.domain.model.Weight

/** Text for a set's target and logged values. [kind] is the session exercise's kind. */
object SetText {
    /** "8 × 135", or for cardio "30:00 · 3 mi" ("30:00" when there is no distance target). */
    fun target(set: SessionSet, kind: ExerciseKind = ExerciseKind.WEIGHTS): String = when (kind) {
        ExerciseKind.WEIGHTS -> "${set.targetReps} × ${Weight.formatNumber(set.targetWeight)}"
        ExerciseKind.CARDIO -> cardio(set.targetDurationSec, set.targetDistance.takeIf { it > 0.0 })
    }

    /**
     * "7 × 135", or "—" if nothing was logged. A half-logged set shows "—" for the missing part.
     * Cardio: "28:30 · 3.1 mi", with "—" for a missing part.
     */
    fun did(set: SessionSet, kind: ExerciseKind = ExerciseKind.WEIGHTS): String = when (kind) {
        ExerciseKind.WEIGHTS ->
            if (set.reps == null && set.weight == null) {
                "—"
            } else {
                "${set.reps ?: "—"} × ${set.weight?.let(Weight::formatNumber) ?: "—"}"
            }
        ExerciseKind.CARDIO ->
            if (set.durationSec == null && set.distance == null) {
                "—"
            } else {
                "${set.durationSec?.let(Cardio::formatTime) ?: "—"} · " +
                    (set.distance?.let(Cardio::formatDistanceWithUnit) ?: "— mi")
            }
    }

    /** "7 × 135 (target 8 × 135)", or "— (target 8 × 135)" if nothing was logged. */
    fun didWithTarget(set: SessionSet, kind: ExerciseKind = ExerciseKind.WEIGHTS): String =
        "${did(set, kind)} (target ${target(set, kind)})"

    private fun cardio(durationSec: Int, distance: Double?): String =
        Cardio.formatTime(durationSec) + (distance?.let { " · " + Cardio.formatDistanceWithUnit(it) } ?: "")
}
