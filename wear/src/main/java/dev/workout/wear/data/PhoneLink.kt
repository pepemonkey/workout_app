package dev.workout.wear.data

import dev.workout.wear.protocol.WatchCommand
import dev.workout.wear.protocol.WatchState
import kotlinx.coroutines.flow.StateFlow

/**
 * The watch's whole view of the phone: it reads the state the phone publishes and sends commands back.
 * The watch never writes data itself, so every screen talks to the phone through this one interface.
 */
interface PhoneLink {
    /** Latest state from the phone; null until one has been received. */
    val state: StateFlow<WatchState?>

    /**
     * Sends [command] to the phone. False if no phone is connected or sending failed.
     * Never throws (except CancellationException).
     */
    suspend fun send(command: WatchCommand): Boolean
}
