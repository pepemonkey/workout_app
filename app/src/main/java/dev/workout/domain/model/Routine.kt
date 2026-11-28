package dev.workout.domain.model

data class Routine(
    val id: String,
    val name: String,
    val sortOrder: Int,
    val exercises: List<Exercise>,
)

/** One target applies to every set of the exercise. */
data class Exercise(
    val id: String,
    val routineId: String,
    val name: String,
    val sortOrder: Int,
    val targetSets: Int,
    val targetReps: Int,
    val targetWeight: Double,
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
)
