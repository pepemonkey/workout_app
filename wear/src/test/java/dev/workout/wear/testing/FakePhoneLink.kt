package dev.workout.wear.testing

import dev.workout.wear.data.PhoneLink
import dev.workout.wear.protocol.WatchCommand
import dev.workout.wear.protocol.WatchState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** In-memory [PhoneLink] for ViewModel tests: push state in, read back what was sent. */
class FakePhoneLink(initial: WatchState? = null) : PhoneLink {
    val mutableState = MutableStateFlow(initial)
    override val state: StateFlow<WatchState?> = mutableState
    val sent = mutableListOf<WatchCommand>()
    var reachable = true

    override suspend fun send(command: WatchCommand): Boolean {
        if (!reachable) return false
        sent += command
        return true
    }
}
