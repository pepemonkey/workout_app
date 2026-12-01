package dev.workout.domain.model

data class Routine(
    val id: String,
    val name: String,
    val sortOrder: Int,
    val exercises: List<Exercise>,
)

/**
 * One target applies to every set of the exercise. A [ExerciseKind.WEIGHTS] exercise uses sets, reps
 * and weight; a [ExerciseKind.CARDIO] one uses [targetDurationSec] and [targetDistance] and always has
 * one set; a [ExerciseKind.SWIM] one uses [targetReps] as the count plus [targetYards] and
 * [targetIntervalSec] and always has one set.
 */
data class Exercise(
    val id: String,
    val routineId: String,
    val name: String,
    val sortOrder: Int,
    val targetSets: Int,
    val targetReps: Int,
    val targetWeight: Double,
    val kind: ExerciseKind = ExerciseKind.WEIGHTS,
    val targetDurationSec: Int = 0,
    /** Miles. */
    val targetDistance: Double = 0.0,
    /** Percent. */
    val targetIncline: Double = 0.0,
    /** Swim interval, whole seconds. */
    val targetIntervalSec: Int = 0,
    /** Swim yards per rep. */
    val targetYards: Int = 0,
)

/** A routine to create, e.g. from the seed file. */
data class NewRoutine(
    val name: String,
    val exercises: List<NewExercise>,
)

data class NewExercise(
    val name: String,
    val targetSets: Int,
    val targetReps: Int,
    val targetWeight: Double,
    val kind: ExerciseKind = ExerciseKind.WEIGHTS,
    val targetDurationSec: Int = 0,
    val targetDistance: Double = 0.0,
    /** Percent. */
    val targetIncline: Double = 0.0,
    /** Swim interval, whole seconds. */
    val targetIntervalSec: Int = 0,
    /** Swim yards per rep. */
    val targetYards: Int = 0,
)
