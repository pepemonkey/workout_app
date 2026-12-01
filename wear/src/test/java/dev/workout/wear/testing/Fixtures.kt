package dev.workout.wear.testing

import dev.workout.domain.model.ExerciseKind
import dev.workout.wear.protocol.WatchNextTarget
import dev.workout.wear.protocol.WatchRoutine
import dev.workout.wear.protocol.WatchSession
import dev.workout.wear.protocol.WatchSessionExercise
import dev.workout.wear.protocol.WatchSet
import dev.workout.wear.protocol.WatchState

/**
 * Hand-built protocol states for the ViewModel tests. A default exercise carries three sets numbered
 * from 1, with ids "<exercise id>-set<n>", so a test can name the set it taps.
 */

val defaultRoutines = listOf(
    WatchRoutine(id = "r1", name = "Push", exerciseCount = 3),
    WatchRoutine(id = "r2", name = "Legs", exerciseCount = 4),
)

fun weightsSet(
    id: String,
    setNumber: Int = 1,
    completed: Boolean = false,
    targetReps: Int = 10,
    targetWeight: Double = 135.0,
    reps: Int? = null,
    weight: Double? = null,
): WatchSet = WatchSet(
    id = id,
    setNumber = setNumber,
    completed = completed,
    targetReps = targetReps,
    targetWeight = targetWeight,
    reps = reps,
    weight = weight,
)

fun cardioSet(
    id: String,
    setNumber: Int = 1,
    completed: Boolean = false,
    targetDurationSec: Int = 1800,
    targetDistance: Double = 0.0,
    targetIncline: Double = 0.0,
    durationSec: Int? = null,
    distance: Double? = null,
    incline: Double? = null,
): WatchSet = WatchSet(
    id = id,
    setNumber = setNumber,
    completed = completed,
    targetReps = 0,
    targetWeight = 0.0,
    targetDurationSec = targetDurationSec,
    targetDistance = targetDistance,
    targetIncline = targetIncline,
    durationSec = durationSec,
    distance = distance,
    incline = incline,
)

/** A swim set's count is [WatchSet.targetReps]/[WatchSet.reps]; the interval is "1:40" by default. */
fun swimSet(
    id: String,
    setNumber: Int = 1,
    completed: Boolean = false,
    targetReps: Int = 10,
    targetYards: Int = 100,
    targetIntervalSec: Int = 100,
    reps: Int? = null,
    intervalSec: Int? = null,
): WatchSet = WatchSet(
    id = id,
    setNumber = setNumber,
    completed = completed,
    targetReps = targetReps,
    targetWeight = 0.0,
    targetIntervalSec = targetIntervalSec,
    targetYards = targetYards,
    reps = reps,
    intervalSec = intervalSec,
)

fun weightsExercise(
    id: String = "ex1",
    name: String = "Bench press",
    sets: List<WatchSet> = List(3) { weightsSet("$id-set${it + 1}", setNumber = it + 1) },
    next: WatchNextTarget? = null,
): WatchSessionExercise =
    WatchSessionExercise(id = id, exerciseId = "$id-routine", name = name, kind = ExerciseKind.WEIGHTS, sets = sets, next = next)

fun cardioExercise(
    id: String = "ex2",
    name: String = "Treadmill",
    sets: List<WatchSet> = listOf(cardioSet("$id-set1")),
    next: WatchNextTarget? = null,
): WatchSessionExercise =
    WatchSessionExercise(id = id, exerciseId = "$id-routine", name = name, kind = ExerciseKind.CARDIO, sets = sets, next = next)

fun swimExercise(
    id: String = "ex3",
    name: String = "Freestyle",
    sets: List<WatchSet> = listOf(swimSet("$id-set1")),
    next: WatchNextTarget? = null,
): WatchSessionExercise =
    WatchSessionExercise(id = id, exerciseId = "$id-routine", name = name, kind = ExerciseKind.SWIM, sets = sets, next = next)

/** Every set checked, so the exercise counts as done. */
fun WatchSessionExercise.asDone(): WatchSessionExercise = copy(sets = sets.map { it.copy(completed = true) })

/** The same exercise with a suggested next-time target, its id taken from the exercise. */
fun WatchSessionExercise.withNext(
    sets: Int,
    reps: Int,
    weight: Double,
    durationSec: Int = 0,
    distance: Double = 0.0,
    incline: Double = 0.0,
    intervalSec: Int = 0,
    yards: Int = 0,
): WatchSessionExercise = copy(
    next = WatchNextTarget(
        exerciseId = exerciseId,
        sets = sets,
        reps = reps,
        weight = weight,
        durationSec = durationSec,
        distance = distance,
        incline = incline,
        intervalSec = intervalSec,
        yards = yards,
    ),
)

/** A state with a session over [exercises], or a sessionless one when called with no exercises. */
fun stateWith(
    vararg exercises: WatchSessionExercise,
    routines: List<WatchRoutine> = defaultRoutines,
    sessionId: String = "session1",
    routineId: String = "r1",
    routineName: String = "Push",
): WatchState = WatchState(
    routines = routines,
    session = if (exercises.isEmpty()) {
        null
    } else {
        WatchSession(
            id = sessionId,
            routineId = routineId,
            routineName = routineName,
            exercises = exercises.toList(),
        )
    },
)
