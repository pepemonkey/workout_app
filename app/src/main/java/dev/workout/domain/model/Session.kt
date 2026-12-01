package dev.workout.domain.model

import java.time.Instant
import java.time.ZoneId

enum class SessionStatus { IN_PROGRESS, COMPLETED, DISCARDED }

data class Session(
    val id: String,
    val routineId: String,
    val routineName: String,
    val status: SessionStatus,
    val startedAt: Instant,
    val completedAt: Instant?,
    val zoneId: ZoneId,
    val notes: String?,
    val exercises: List<SessionExercise>,
) {
    val totalSets: Int get() = exercises.sumOf { it.sets.size }
    val completedSets: Int get() = exercises.sumOf { ex -> ex.sets.count { it.completed } }
}

data class SessionExercise(
    val id: String,
    val sessionId: String,
    val exerciseId: String,
    val exerciseName: String,
    val sortOrder: Int,
    val sets: List<SessionSet>,
    /** Snapshot of the exercise kind when the session started. */
    val kind: ExerciseKind = ExerciseKind.WEIGHTS,
) {
    /** Done when it has sets and every one of them is checked. */
    val isDone: Boolean get() = sets.isNotEmpty() && sets.all { it.completed }
}

data class SessionSet(
    val id: String,
    val sessionExerciseId: String,
    val setNumber: Int,
    /** What was actually done; null = not logged yet. */
    val reps: Int?,
    /** What was actually done, in pounds; null = not logged yet. */
    val weight: Double?,
    /** The plan for this set. */
    val targetReps: Int,
    val targetWeight: Double,
    val completed: Boolean,
    /** Cardio plan for this set (zero for weights sets). */
    val targetDurationSec: Int = 0,
    val targetDistance: Double = 0.0,
    /** Cardio time done, whole seconds; null = not logged yet. */
    val durationSec: Int? = null,
    /** Cardio distance done, miles; null = not logged yet. */
    val distance: Double? = null,
    /** Cardio incline plan for this set (zero for weights sets). */
    val targetIncline: Double = 0.0,
    /** Cardio incline used, percent; null = not logged yet. */
    val incline: Double? = null,
    /** Swim plan for this set: interval, whole seconds (zero for non-swim sets). */
    val targetIntervalSec: Int = 0,
    /** Swim plan for this set: yards per rep (zero for non-swim sets). */
    val targetYards: Int = 0,
    /** Swim interval done, whole seconds; null = not logged yet. */
    val intervalSec: Int? = null,
)

/** One of a set's logged ("did") values. */
enum class LoggedField { REPS, WEIGHT, DURATION, DISTANCE, INCLINE, INTERVAL }

/** A row in the History list. */
data class SessionSummary(
    val id: String,
    val routineName: String,
    val startedAt: Instant,
    val completedAt: Instant?,
    val zoneId: ZoneId,
    val completedSets: Int,
    val totalSets: Int,
)

/** The targets to write to an exercise when a session is finished. */
data class NextTarget(
    val exerciseId: String,
    val sets: Int,
    val reps: Int,
    val weight: Double,
    /** Cardio targets; null leaves the stored value as it is. */
    val durationSec: Int? = null,
    val distance: Double? = null,
    val incline: Double? = null,
    /** Swim targets; null leaves the stored value as it is. */
    val intervalSec: Int? = null,
    val yards: Int? = null,
)
