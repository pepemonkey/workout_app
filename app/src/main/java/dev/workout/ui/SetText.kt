package dev.workout.ui

import dev.workout.domain.model.Cardio
import dev.workout.domain.model.ExerciseKind
import dev.workout.domain.model.SessionExercise
import dev.workout.domain.model.SessionSet
import dev.workout.domain.model.Swim
import dev.workout.domain.model.Weight

/** Text for a set's target and logged values. [kind] is the session exercise's kind. */
object SetText {
    /**
     * "8 × 135", for cardio "30:00 · 3 mi · 2% incline" or for swim "10 × 100 yd @ 1:40". A zero
     * distance or incline target is left out ("30:00"); so are zero swim yards and interval
     * ("10 @ 1:40").
     */
    fun target(set: SessionSet, kind: ExerciseKind = ExerciseKind.WEIGHTS): String = when (kind) {
        ExerciseKind.WEIGHTS -> "${set.targetReps} × ${Weight.formatNumber(set.targetWeight)}"
        ExerciseKind.CARDIO -> Cardio.formatTime(set.targetDurationSec) +
            (set.targetDistance.takeIf { it > 0.0 }?.let { " · " + Cardio.formatDistanceWithUnit(it) } ?: "") +
            (set.targetIncline.takeIf { it > 0.0 }?.let { " · " + Cardio.formatInclineWithUnit(it) } ?: "")
        ExerciseKind.SWIM -> Swim.formatTarget(set.targetReps, set.targetYards, set.targetIntervalSec)
    }

    /**
     * The target, when every set of [exercise] has the same one, so it can be shown once for the
     * exercise instead of on every set row. Null if there are no sets or their targets differ.
     */
    fun sharedTarget(exercise: SessionExercise): String? {
        val targets = exercise.sets.map { target(it, exercise.kind) }.distinct()
        return targets.singleOrNull()
    }

    /**
     * "Target: 15 × 135 lb" or "Target: 30:00 · 3 mi" or "Target: 10 × 100 yd @ 1:40" for
     * [sharedTarget], or null.
     */
    fun sharedTargetLabel(exercise: SessionExercise): String? = sharedTarget(exercise)?.let {
        "Target: $it" + if (exercise.kind == ExerciseKind.WEIGHTS) " lb" else ""
    }

    /**
     * "7 × 135", or "—" if nothing was logged. A half-logged set shows "—" for the missing part.
     * Cardio: "28:30 · 3.1 mi", with "—" for a missing part, plus " · 2% incline" when an incline was
     * logged. Swim: "9 @ 1:45", with "—" for a missing part.
     */
    fun did(set: SessionSet, kind: ExerciseKind = ExerciseKind.WEIGHTS): String = when (kind) {
        ExerciseKind.WEIGHTS ->
            if (set.reps == null && set.weight == null) {
                "—"
            } else {
                "${set.reps ?: "—"} × ${set.weight?.let(Weight::formatNumber) ?: "—"}"
            }
        ExerciseKind.CARDIO ->
            if (set.durationSec == null && set.distance == null && set.incline == null) {
                "—"
            } else {
                "${set.durationSec?.let(Cardio::formatTime) ?: "—"} · " +
                    (set.distance?.let(Cardio::formatDistanceWithUnit) ?: "— mi") +
                    (set.incline?.let { " · " + Cardio.formatInclineWithUnit(it) } ?: "")
            }
        ExerciseKind.SWIM ->
            if (set.reps == null && set.intervalSec == null) {
                "—"
            } else {
                "${set.reps ?: "—"} @ ${set.intervalSec?.let(Swim::formatInterval) ?: "—"}"
            }
    }

    /** "7 × 135 (target 8 × 135)", or "— (target 8 × 135)" if nothing was logged. */
    fun didWithTarget(set: SessionSet, kind: ExerciseKind = ExerciseKind.WEIGHTS): String =
        "${did(set, kind)} (target ${target(set, kind)})"
}
