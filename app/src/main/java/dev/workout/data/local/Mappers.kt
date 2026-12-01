package dev.workout.data.local

import dev.workout.domain.model.Exercise
import dev.workout.domain.model.ExerciseKind
import dev.workout.domain.model.Routine
import dev.workout.domain.model.Session
import dev.workout.domain.model.SessionExercise
import dev.workout.domain.model.SessionSet
import dev.workout.domain.model.SessionStatus
import dev.workout.domain.model.SessionSummary
import java.time.Instant
import java.time.ZoneId

fun ExerciseEntity.toDomain(): Exercise = Exercise(
    id = id,
    routineId = routineId,
    name = name,
    sortOrder = sortOrder,
    targetSets = targetSets,
    targetReps = targetReps,
    targetWeight = targetWeight,
    kind = ExerciseKind.valueOf(kind),
    targetDurationSec = targetDurationSec,
    targetDistance = targetDistance,
    targetIncline = targetIncline,
    targetIntervalSec = targetIntervalSec,
    targetYards = targetYards,
)

fun RoutineEntity.toDomain(exercises: List<ExerciseEntity>): Routine = Routine(
    id = id,
    name = name,
    sortOrder = sortOrder,
    exercises = exercises.sortedBy { it.sortOrder }.map { it.toDomain() },
)

fun SessionSetEntity.toDomain(): SessionSet = SessionSet(
    id = id,
    sessionExerciseId = sessionExerciseId,
    setNumber = setNumber,
    reps = reps,
    weight = weight,
    targetReps = targetReps,
    targetWeight = targetWeight,
    completed = completed,
    targetDurationSec = targetDurationSec,
    targetDistance = targetDistance,
    durationSec = durationSec,
    distance = distance,
    targetIncline = targetIncline,
    incline = incline,
    targetIntervalSec = targetIntervalSec,
    targetYards = targetYards,
    intervalSec = intervalSec,
)

fun SessionExerciseEntity.toDomain(sets: List<SessionSetEntity>): SessionExercise = SessionExercise(
    id = id,
    sessionId = sessionId,
    exerciseId = exerciseId,
    exerciseName = exerciseName,
    sortOrder = sortOrder,
    sets = sets.sortedBy { it.setNumber }.map { it.toDomain() },
    kind = ExerciseKind.valueOf(kind),
)

/** Builds a full session. [sets] may hold the sets of every exercise in the session. */
fun SessionEntity.toDomain(
    exercises: List<SessionExerciseEntity>,
    sets: List<SessionSetEntity>,
): Session {
    val setsByExercise = sets.groupBy { it.sessionExerciseId }
    return Session(
        id = id,
        routineId = routineId,
        routineName = routineName,
        status = SessionStatus.valueOf(status),
        startedAt = Instant.ofEpochMilli(startedAt),
        completedAt = completedAt?.let(Instant::ofEpochMilli),
        zoneId = ZoneId.of(zoneId),
        notes = notes,
        exercises = exercises.sortedBy { it.sortOrder }
            .map { it.toDomain(setsByExercise[it.id].orEmpty()) },
    )
}

fun SessionSummaryRow.toDomain(): SessionSummary = SessionSummary(
    id = id,
    routineName = routineName,
    startedAt = Instant.ofEpochMilli(startedAt),
    completedAt = completedAt?.let(Instant::ofEpochMilli),
    zoneId = ZoneId.of(zoneId),
    completedSets = completedSets,
    totalSets = totalSets,
)
