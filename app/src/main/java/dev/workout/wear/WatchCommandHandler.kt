package dev.workout.wear

import android.util.Log
import dev.workout.domain.model.NextTarget
import dev.workout.domain.model.Session
import dev.workout.domain.model.SessionStatus
import dev.workout.domain.repository.RoutineRepository
import dev.workout.domain.repository.SessionAlreadyInProgressException
import dev.workout.domain.repository.SessionRepository
import dev.workout.wear.protocol.WatchCommand
import dev.workout.wear.protocol.WatchNextTarget
import kotlinx.coroutines.CancellationException

/**
 * Applies a [WatchCommand] the watch sent, through the same repositories the phone screens use; the
 * watch never writes data itself.
 *
 * Every command carries ids taken from a snapshot the watch may already be behind, so any of them can
 * be stale: the routine is gone, the session finished on the phone, the set was removed. Those are
 * ignored and reported as false. Nothing here throws — the listener works through the commands in
 * order, and one that no longer applies must not drop the ones queued behind it.
 */
class WatchCommandHandler(
    private val routineRepository: RoutineRepository,
    private val sessionRepository: SessionRepository,
) {

    /** Applies [command]. Returns false if it was ignored or failed; never throws (except CancellationException). */
    suspend fun handle(command: WatchCommand): Boolean =
        try {
            applyCommand(command)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't apply $command", e)
            false
        }

    private suspend fun applyCommand(command: WatchCommand): Boolean = when (command) {
        // Nothing to write: the publisher pushes the state on its own.
        WatchCommand.RequestState -> true

        is WatchCommand.Start -> start(command.routineId)

        is WatchCommand.SetCompleted -> {
            sessionRepository.setSetCompleted(command.setId, command.completed)
            true
        }

        // The watch's steppers can step below zero and the repositories reject negative values,
        // so the counts are floored here. The decimals are floored by their own normalizers.
        is WatchCommand.UpdateReps -> {
            sessionRepository.updateSetReps(command.setId, command.reps.coerceAtLeast(0))
            true
        }

        is WatchCommand.UpdateWeight -> {
            sessionRepository.updateSetWeight(command.setId, command.weight)
            true
        }

        is WatchCommand.UpdateDuration -> {
            sessionRepository.updateSetDuration(command.setId, command.durationSec.coerceAtLeast(0))
            true
        }

        is WatchCommand.UpdateDistance -> {
            sessionRepository.updateSetDistance(command.setId, command.distance)
            true
        }

        is WatchCommand.UpdateIncline -> {
            sessionRepository.updateSetIncline(command.setId, command.incline)
            true
        }

        is WatchCommand.UpdateInterval -> {
            sessionRepository.updateSetInterval(command.setId, command.intervalSec.coerceAtLeast(0))
            true
        }

        is WatchCommand.Finish -> finish(command)

        is WatchCommand.Discard -> discard(command)
    }

    private suspend fun start(routineId: String): Boolean {
        // A routine deleted or soft-deleted on the phone while the watch still listed it.
        if (routineRepository.getRoutine(routineId) == null) return false
        return try {
            sessionRepository.startSession(routineId)
            true
        } catch (e: SessionAlreadyInProgressException) {
            // Started on the phone in the meantime; the watch picks that one up from the next state.
            false
        }
    }

    private suspend fun finish(command: WatchCommand.Finish): Boolean {
        val session = inProgressSession(command.sessionId) ?: return false
        // Notes are typed on the phone, which the watch never sees, so a save from the watch keeps them.
        sessionRepository.finishSession(
            command.sessionId,
            command.targets.map { it.toNextTarget() },
            notes = session.notes,
        )
        return true
    }

    private suspend fun discard(command: WatchCommand.Discard): Boolean {
        if (inProgressSession(command.sessionId) == null) return false
        sessionRepository.discardSession(command.sessionId)
        return true
    }

    /** The session when it exists and is still IN_PROGRESS; null for a stale command. */
    private suspend fun inProgressSession(sessionId: String): Session? =
        sessionRepository.getSession(sessionId)?.takeIf { it.status == SessionStatus.IN_PROGRESS }

    private fun WatchNextTarget.toNextTarget(): NextTarget = NextTarget(
        exerciseId = exerciseId,
        // finishSession rejects an empty or negative target, and the watch can step both down to zero.
        sets = sets.coerceAtLeast(1),
        reps = reps.coerceAtLeast(0),
        weight = weight,
        durationSec = durationSec,
        distance = distance,
        incline = incline,
        intervalSec = intervalSec,
        yards = yards,
    )

    private companion object {
        const val TAG = "WatchCommandHandler"
    }
}
