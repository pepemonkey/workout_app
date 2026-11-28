package dev.workout.domain.model

/**
 * The default "Next time" targets for one exercise after a session:
 * - sets = the number of checked sets
 * - reps and weight = the values of the last checked set (by set number)
 * - an exercise with no checked sets keeps its current targets
 */
fun defaultNextTarget(sessionExercise: SessionExercise, current: Exercise): NextTarget {
    val checked = sessionExercise.sets.filter { it.completed }.sortedBy { it.setNumber }
    val last = checked.lastOrNull()
        ?: return NextTarget(current.id, current.targetSets, current.targetReps, current.targetWeight)
    return NextTarget(current.id, sets = checked.size, reps = last.reps, weight = last.weight)
}
