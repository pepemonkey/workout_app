package dev.workout.domain.repository

import dev.workout.domain.model.NewRoutine
import dev.workout.domain.model.Routine
import dev.workout.domain.model.RoutineDraft
import kotlinx.coroutines.flow.Flow

/** Thrown when editing or deleting a routine that has an IN_PROGRESS session. */
class RoutineInUseException(val routineId: String) :
    IllegalStateException("Routine $routineId has a workout in progress")

interface RoutineRepository {
    /** Routines in sortOrder, each with its exercises in sortOrder. */
    fun observeRoutines(): Flow<List<Routine>>

    suspend fun getRoutine(id: String): Routine?

    /**
     * Inserts [routines] in one transaction, in list order, unless any routine already exists.
     * Returns true if it inserted.
     */
    suspend fun seedIfEmpty(routines: List<NewRoutine>): Boolean

    /**
     * Creates a routine after every existing one (soft-deleted included), in one transaction.
     * @throws IllegalArgumentException if the draft isn't valid.
     */
    suspend fun createRoutine(draft: RoutineDraft): Routine

    /**
     * Applies [draft] in one transaction. Exercises with an id are updated in place (keeping their id),
     * exercises without one are created, and exercises left out are soft-deleted. Exercise order
     * follows the draft. Only rows that change are written.
     * @throws IllegalArgumentException if the draft isn't valid, the routine doesn't exist, or a draft
     *   exercise id isn't one of this routine's exercises.
     * @throws RoutineInUseException if the routine has an IN_PROGRESS session.
     */
    suspend fun updateRoutine(id: String, draft: RoutineDraft): Routine

    /**
     * Soft-deletes the routine and its exercises.
     * @throws RoutineInUseException if the routine has an IN_PROGRESS session.
     */
    suspend fun deleteRoutine(id: String)
}
