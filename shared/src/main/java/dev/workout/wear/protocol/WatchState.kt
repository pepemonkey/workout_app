package dev.workout.wear.protocol

import dev.workout.domain.model.ExerciseKind
import kotlinx.serialization.Serializable

/** Everything the watch can show: the routine list and the session in progress, if any. */
@Serializable
data class WatchState(
    val routines: List<WatchRoutine>,
    val session: WatchSession?,
)

@Serializable
data class WatchRoutine(
    val id: String,
    val name: String,
    val exerciseCount: Int,
)

@Serializable
data class WatchSession(
    val id: String,
    val routineId: String,
    val routineName: String,
    val exercises: List<WatchSessionExercise>,
)

@Serializable
data class WatchSessionExercise(
    /** The session exercise id; what the watch addresses updates at. */
    val id: String,
    /** The routine exercise id this row was snapshotted from; matches [WatchNextTarget.exerciseId]. */
    val exerciseId: String,
    val name: String,
    val kind: ExerciseKind,
    val sets: List<WatchSet>,
    /** Suggested next-time target; null if the exercise is no longer in the routine. */
    val next: WatchNextTarget?,
) {
    /** Done when it has sets and every one of them is checked. */
    val isDone: Boolean get() = sets.isNotEmpty() && sets.all { it.completed }
}

@Serializable
data class WatchSet(
    val id: String,
    val setNumber: Int,
    val completed: Boolean,
    val targetReps: Int,
    val targetWeight: Double,
    val targetDurationSec: Int = 0,
    val targetDistance: Double = 0.0,
    val targetIncline: Double = 0.0,
    val targetIntervalSec: Int = 0,
    val targetYards: Int = 0,
    val reps: Int? = null,
    val weight: Double? = null,
    val durationSec: Int? = null,
    val distance: Double? = null,
    val incline: Double? = null,
    val intervalSec: Int? = null,
)

@Serializable
data class WatchNextTarget(
    val exerciseId: String,
    val sets: Int,
    val reps: Int,
    val weight: Double,
    val durationSec: Int = 0,
    val distance: Double = 0.0,
    val incline: Double = 0.0,
    val intervalSec: Int = 0,
    val yards: Int = 0,
)
