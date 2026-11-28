package dev.workout.domain.repository

import dev.workout.domain.model.NewRoutine
import dev.workout.domain.model.Routine
import kotlinx.coroutines.flow.Flow

interface RoutineRepository {
    /** Routines in sortOrder, each with its exercises in sortOrder. */
    fun observeRoutines(): Flow<List<Routine>>

    suspend fun getRoutine(id: String): Routine?

    /**
     * Inserts [routines] in one transaction, in list order, unless any routine already exists.
     * Returns true if it inserted.
     */
    suspend fun seedIfEmpty(routines: List<NewRoutine>): Boolean
}
