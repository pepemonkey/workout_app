package dev.workout.domain.model

/** A routine being created or edited. Exercises are in display order. */
data class RoutineDraft(
    val name: String,
    val exercises: List<ExerciseDraft>,
) {
    /** What's wrong with the draft, as messages for the user; empty when it can be saved. */
    fun problems(): List<String> = buildList {
        if (name.isBlank()) add("Give the routine a name.")
        if (exercises.isEmpty()) add("Add at least one exercise.")
        if (exercises.any { it.name.isBlank() }) add("Every exercise needs a name.")
        if (exercises.any { it.targetSets < MIN_SETS }) add("Each exercise needs at least $MIN_SETS set.")
        if (exercises.any { it.targetReps < 0 }) add("Reps can't be negative.")
        if (exercises.any { it.targetWeight.isNaN() || it.targetWeight < 0 }) add("Weight can't be negative.")
        if (exercises.any { it.targetDurationSec < 0 }) add("Time can't be negative.")
        if (exercises.any { it.targetDistance.isNaN() || it.targetDistance < 0 }) add("Distance can't be negative.")
        if (exercises.any { it.targetIncline.isNaN() || it.targetIncline < 0 }) add("Incline can't be negative.")
        if (exercises.any { it.targetIntervalSec < 0 }) add("Interval can't be negative.")
        if (exercises.any { it.targetYards < 0 }) add("Yards can't be negative.")
    }

    val isValid: Boolean get() = problems().isEmpty()

    companion object {
        const val MIN_SETS = 1
    }
}

/** [id] is null for an exercise that doesn't exist yet. */
data class ExerciseDraft(
    val id: String?,
    val name: String,
    val targetSets: Int,
    val targetReps: Int,
    val targetWeight: Double,
    val kind: ExerciseKind = ExerciseKind.WEIGHTS,
    /** Cardio target time, whole seconds. */
    val targetDurationSec: Int = 0,
    /** Cardio target distance, miles. */
    val targetDistance: Double = 0.0,
    /** Cardio target incline, percent. */
    val targetIncline: Double = 0.0,
    /** Swim interval, whole seconds. */
    val targetIntervalSec: Int = 0,
    /** Swim yards per rep. */
    val targetYards: Int = 0,
)
