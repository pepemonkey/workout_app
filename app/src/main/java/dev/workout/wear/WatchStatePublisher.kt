package dev.workout.wear

import android.util.Log
import dev.workout.domain.repository.RoutineRepository
import dev.workout.domain.repository.SessionRepository
import dev.workout.wear.protocol.WearJson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

/** Where a published snapshot goes. */
fun interface WatchStateSink {
    suspend fun publish(bytes: ByteArray)
}

/**
 * Keeps the watch's copy of the phone's state current: every routine or in-progress-session change is
 * pushed to [sink] as an encoded [dev.workout.wear.protocol.WatchState].
 *
 * Started from [dev.workout.App.onCreate] so it lives as long as the process — the watch has no way to
 * ask for a missed update, so a publisher that only ran while a screen was up would leave it stale.
 */
class WatchStatePublisher(
    private val routineRepository: RoutineRepository,
    private val sessionRepository: SessionRepository,
    private val sink: WatchStateSink,
) {

    /** Publishes the current state and then every change to it, until [scope] is cancelled. */
    fun start(scope: CoroutineScope): Job =
        combine(
            routineRepository.observeRoutines(),
            sessionRepository.observeInProgressSession(),
        ) { routines, session -> buildWatchState(routines, session) }
            // The watch re-reads the DataItem on every change, so a write that doesn't alter the
            // snapshot (session notes, which it never shows) must not wake it.
            .distinctUntilChanged()
            .onEach { state ->
                try {
                    sink.publish(WearJson.encodeState(state))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // The watch is unreachable while the phone is unpaired or asleep. The next change
                    // publishes again, and a state that is merely late is better than one that stopped.
                    Log.w(TAG, "Couldn't publish watch state", e)
                }
            }
            .launchIn(scope)

    private companion object {
        const val TAG = "WatchStatePublisher"
    }
}
