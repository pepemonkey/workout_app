package dev.workout.wear.ui

import dev.workout.domain.model.Cardio
import dev.workout.domain.model.ExerciseKind
import dev.workout.domain.model.Swim
import dev.workout.domain.model.Weight
import dev.workout.wear.protocol.WatchSessionExercise
import dev.workout.wear.protocol.WatchSet

/** Shown when a command didn't reach the phone, so a silent no-op never looks like a saved change. */
const val PHONE_UNREACHABLE = "Phone not reachable"

/**
 * Set text for the watch, with the phone's `SetText.target` rules so both devices show the same
 * string for the same set.
 */
object WatchText {

    /** "10 × 135", "30:00 · 3 mi · 2% incline" or "10 × 100 yd @ 1:40". [kind] is the exercise's kind. */
    fun target(set: WatchSet, kind: ExerciseKind): String = when (kind) {
        ExerciseKind.WEIGHTS -> "${set.targetReps} × ${Weight.formatNumber(set.targetWeight)}"
        ExerciseKind.CARDIO -> Cardio.formatTime(set.targetDurationSec) +
            (set.targetDistance.takeIf { it > 0.0 }?.let { " · " + Cardio.formatDistanceWithUnit(it) } ?: "") +
            (set.targetIncline.takeIf { it > 0.0 }?.let { " · " + Cardio.formatInclineWithUnit(it) } ?: "")
        ExerciseKind.SWIM -> Swim.formatTarget(set.targetReps, set.targetYards, set.targetIntervalSec)
    }

    /** [target] with each value taken from what was logged, falling back to the target per field. */
    fun logged(set: WatchSet, kind: ExerciseKind): String = target(set.asLogged(), kind)

    /**
     * The target shown once for the whole exercise: "3 × 10 × 135 lb" for weights, plain for the
     * other kinds. Empty when the exercise has no sets or their targets differ.
     */
    fun exerciseTarget(exercise: WatchSessionExercise): String {
        val shared = exercise.sets.map { target(it, exercise.kind) }.distinct().singleOrNull() ?: return ""
        return if (exercise.kind == ExerciseKind.WEIGHTS) "${exercise.sets.size} × $shared lb" else shared
    }

    /** The logged values moved into the target fields, so [target] formats what was actually done. */
    private fun WatchSet.asLogged(): WatchSet = copy(
        targetReps = reps ?: targetReps,
        targetWeight = weight ?: targetWeight,
        targetDurationSec = durationSec ?: targetDurationSec,
        targetDistance = distance ?: targetDistance,
        targetIncline = incline ?: targetIncline,
        targetIntervalSec = intervalSec ?: targetIntervalSec,
    )
}
