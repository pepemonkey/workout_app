package dev.workout.wear.protocol

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A request from the watch to the phone. The phone applies these in order through its repositories;
 * the watch never writes data itself.
 *
 * Encoded with the polymorphic discriminator, so every payload carries `"type"` (the SerialName).
 */
@Serializable
sealed interface WatchCommand {

    /** Sent by the watch on connect to ask for a fresh [WatchState]. */
    @Serializable
    @SerialName("request_state")
    data object RequestState : WatchCommand

    @Serializable
    @SerialName("start")
    data class Start(
        val routineId: String,
    ) : WatchCommand

    @Serializable
    @SerialName("set_completed")
    data class SetCompleted(
        val setId: String,
        val completed: Boolean,
    ) : WatchCommand

    @Serializable
    @SerialName("update_reps")
    data class UpdateReps(
        val setId: String,
        val reps: Int,
    ) : WatchCommand

    @Serializable
    @SerialName("update_weight")
    data class UpdateWeight(
        val setId: String,
        val weight: Double,
    ) : WatchCommand

    @Serializable
    @SerialName("update_duration")
    data class UpdateDuration(
        val setId: String,
        val durationSec: Int,
    ) : WatchCommand

    @Serializable
    @SerialName("update_distance")
    data class UpdateDistance(
        val setId: String,
        val distance: Double,
    ) : WatchCommand

    @Serializable
    @SerialName("update_incline")
    data class UpdateIncline(
        val setId: String,
        val incline: Double,
    ) : WatchCommand

    @Serializable
    @SerialName("update_interval")
    data class UpdateInterval(
        val setId: String,
        val intervalSec: Int,
    ) : WatchCommand

    /** Finish the session, writing [targets] as the next-time targets. */
    @Serializable
    @SerialName("finish")
    data class Finish(
        val sessionId: String,
        val targets: List<WatchNextTarget>,
    ) : WatchCommand

    @Serializable
    @SerialName("discard")
    data class Discard(
        val sessionId: String,
    ) : WatchCommand
}
