package dev.workout.wear

import dev.workout.domain.model.Exercise
import dev.workout.domain.model.ExerciseKind
import dev.workout.domain.model.Routine
import dev.workout.domain.model.Session
import dev.workout.domain.model.SessionExercise
import dev.workout.domain.model.SessionSet
import dev.workout.wear.protocol.WatchNextTarget
import dev.workout.wear.protocol.WatchRoutine
import dev.workout.wear.protocol.WatchSession
import dev.workout.wear.protocol.WatchSessionExercise
import dev.workout.wear.protocol.WatchSet
import dev.workout.wear.protocol.WatchState

/**
 * The snapshot the watch shows: the routine list and the session in progress, if any, with a
 * suggested next-time target per session exercise.
 */
fun buildWatchState(routines: List<Routine>, session: Session?): WatchState = WatchState(
    routines = routines.map { WatchRoutine(id = it.id, name = it.name, exerciseCount = it.exercises.size) },
    session = session?.let { snap ->
        // The routine the session was started from; null once it has been deleted or replaced.
        val routine = routines.firstOrNull { it.id == snap.routineId }
        WatchSession(
            id = snap.id,
            routineId = snap.routineId,
            routineName = snap.routineName,
            exercises = snap.exercises.map { exercise ->
                val current = routine?.exercises?.firstOrNull { it.id == exercise.exerciseId }
                WatchSessionExercise(
                    id = exercise.id,
                    exerciseId = exercise.exerciseId,
                    name = exercise.exerciseName,
                    kind = exercise.kind,
                    sets = exercise.sets.map { it.toWatchSet() },
                    next = current?.let { suggestNextTarget(it, exercise) },
                )
            },
        )
    },
)

/**
 * The target to prefill the Finish screen with: the exercise's current targets, with whatever the
 * last checked set actually did in place of the fields that kind logs.
 */
fun suggestNextTarget(current: Exercise, sessionExercise: SessionExercise): WatchNextTarget {
    val base = WatchNextTarget(
        exerciseId = current.id,
        sets = current.targetSets,
        reps = current.targetReps,
        weight = current.targetWeight,
        durationSec = current.targetDurationSec,
        distance = current.targetDistance,
        incline = current.targetIncline,
        intervalSec = current.targetIntervalSec,
        yards = current.targetYards,
    )
    // A set can be checked with a field left empty, so each override falls back on its own.
    val done = sessionExercise.sets.lastOrNull { it.completed } ?: return base
    return when (sessionExercise.kind) {
        ExerciseKind.WEIGHTS -> base.copy(
            reps = done.reps ?: base.reps,
            weight = done.weight ?: base.weight,
        )
        ExerciseKind.CARDIO -> base.copy(
            durationSec = done.durationSec ?: base.durationSec,
            distance = done.distance ?: base.distance,
            incline = done.incline ?: base.incline,
        )
        ExerciseKind.SWIM -> base.copy(
            reps = done.reps ?: base.reps,
            intervalSec = done.intervalSec ?: base.intervalSec,
        )
    }
}

private fun SessionSet.toWatchSet(): WatchSet = WatchSet(
    id = id,
    setNumber = setNumber,
    completed = completed,
    targetReps = targetReps,
    targetWeight = targetWeight,
    targetDurationSec = targetDurationSec,
    targetDistance = targetDistance,
    targetIncline = targetIncline,
    targetIntervalSec = targetIntervalSec,
    targetYards = targetYards,
    reps = reps,
    weight = weight,
    durationSec = durationSec,
    distance = distance,
    incline = incline,
    intervalSec = intervalSec,
)
