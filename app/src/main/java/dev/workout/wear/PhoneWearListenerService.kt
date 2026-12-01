package dev.workout.wear

import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import dev.workout.App
import dev.workout.wear.protocol.WearJson
import dev.workout.wear.protocol.WearPaths
import kotlinx.coroutines.runBlocking

/**
 * Applies the commands the watch sends on [WearPaths.COMMAND]. Play services starts it when a message
 * arrives, so it lives and dies with the app process like [WatchStatePublisher] — the watch is a remote
 * for this process's database and never holds data of its own.
 */
class PhoneWearListenerService : WearableListenerService() {

    /**
     * Play services calls this one message at a time on a background thread; [runBlocking] keeps the
     * commands in that order instead of letting overlapping writes interleave in the database.
     */
    override fun onMessageReceived(event: MessageEvent) {
        if (event.path != WearPaths.COMMAND) return
        // A payload from another device is not trusted: an undecodable one is dropped, not crashed on.
        val command = WearJson.decodeCommand(event.data) ?: return
        val container = (application as App).container
        runBlocking { container.watchCommandHandler.handle(command) }
    }
}
