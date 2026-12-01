package dev.workout.domain.repository

import dev.workout.domain.model.LoggedField
import dev.workout.domain.model.NextTarget
import dev.workout.domain.model.Session
import dev.workout.domain.model.SessionSummary
import java.time.Instant
import kotlinx.coroutines.flow.Flow

/** Thrown when starting a session while another one is still IN_PROGRESS. */
class SessionAlreadyInProgressException(val sessionId: String) :
    IllegalStateException("Session $sessionId is already in progress")

interface SessionRepository {
    /** The IN_PROGRESS session, or null. */
    fun observeInProgressSession(): Flow<Session?>

    fun observeSession(id: String): Flow<Session?>

    suspend fun getSession(id: String): Session?

    /**
     * Starts a session for the routine, copying names and creating targetSets set rows per exercise.
     * @throws SessionAlreadyInProgressException if a session is already IN_PROGRESS.
     */
    suspend fun startSession(routineId: String): Session

    suspend fun updateSetReps(setId: String, reps: Int)

    /** Sets the weight and carries it down to the later unchecked sets of the same exercise. */
    suspend fun updateSetWeight(setId: String, weight: Double)

    /**
     * Sets one logged value back to "not logged" (null), leaving the checkbox as it is. A cleared weight
     * carries down to the later unchecked sets, like [updateSetWeight]; other fields change only this set.
     */
    suspend fun clearSetValue(setId: String, field: LoggedField)

    /** Cardio: the time actually done, in whole seconds. */
    suspend fun updateSetDuration(setId: String, durationSec: Int)

    /** Cardio: the distance actually done, in miles (rounded to 0.01). */
    suspend fun updateSetDistance(setId: String, distance: Double)

    /** Cardio: the incline actually used, in percent (rounded to 0.5). */
    suspend fun updateSetIncline(setId: String, incline: Double)

    /** Swim interval done, whole seconds (>= 0). */
    suspend fun updateSetInterval(setId: String, intervalSec: Int)

    /**
     * Checking a set with no logged values fills them from its target (reps and weight, or time, distance
     * and incline for cardio, or count and interval for swim); entered values are kept.
     */
    suspend fun setSetCompleted(setId: String, completed: Boolean)

    /** Adds an unchecked, unlogged set that copies the last set's target. */
    suspend fun addSet(sessionExerciseId: String)

    /** Soft-deletes the set and renumbers the remaining sets of that exercise. */
    suspend fun removeSet(setId: String)

    suspend fun updateNotes(sessionId: String, notes: String?)

    /** Marks an IN_PROGRESS session DISCARDED. Exercise targets are not touched. */
    suspend fun discardSession(sessionId: String)

    /**
     * In one transaction: marks the session COMPLETED with completedAt and notes, and writes
     * [nextTargets] to the exercise targets.
     */
    suspend fun finishSession(sessionId: String, nextTargets: List<NextTarget>, notes: String?)

    /** COMPLETED sessions, newest first. */
    fun observeCompletedSessions(): Flow<List<SessionSummary>>

    /** Routine id → latest completedAt of its COMPLETED sessions. Routines never finished are absent. */
    fun observeLastCompletedByRoutine(): Flow<Map<String, Instant>>
}
