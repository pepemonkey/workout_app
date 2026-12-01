package dev.workout.wear.data

import android.content.Context
import android.net.Uri
import android.util.Log
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.Wearable
import dev.workout.wear.protocol.WearJson
import dev.workout.wear.protocol.WearPaths
import dev.workout.wear.protocol.WatchCommand
import dev.workout.wear.protocol.WatchState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * The real [PhoneLink], over the Wear Data Layer: the phone's snapshot at [WearPaths.STATE] becomes
 * [state] and commands go out as messages on [WearPaths.COMMAND].
 *
 * Commands are addressed to a connected node rather than to "the phone" because the Data Layer only
 * knows nodes; the paired phone is the nearby one. Over Bluetooth through Google Play services, so the
 * watch app declares no `INTERNET` permission.
 */
class DataLayerPhoneLink(
    context: Context,
    scope: CoroutineScope,
) : PhoneLink, DataClient.OnDataChangedListener {

    private val appContext = context.applicationContext
    private val dataClient: DataClient = Wearable.getDataClient(appContext)
    private val messageClient: MessageClient = Wearable.getMessageClient(appContext)
    private val nodeClient = Wearable.getNodeClient(appContext)

    private val _state = MutableStateFlow<WatchState?>(null)
    override val state: StateFlow<WatchState?> = _state.asStateFlow()

    init {
        dataClient.addListener(this)
        // The DataItem outlives the watch app, so whatever the phone published while this process was
        // dead is still readable — without this the screen would stay empty until the next change.
        scope.launch { loadCurrent() }
    }

    private suspend fun loadCurrent() {
        val uri = Uri.Builder().scheme(SCHEME).path(WearPaths.STATE).build()
        try {
            val buffer = dataClient.getDataItems(uri).await()
            try {
                if (buffer.count > 0) decode(buffer[0])
            } finally {
                // The buffer holds a CursorWindow; not releasing it leaks, whatever else happened.
                buffer.release()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Play services is not ready yet on a cold start; [onDataChanged] supplies later state.
            Log.w(TAG, "Couldn't read the published state", e)
        }
    }

    override fun onDataChanged(events: DataEventBuffer) {
        for (event in events) {
            if (event.type == DataEvent.TYPE_CHANGED && event.dataItem.uri.path == WearPaths.STATE) {
                decode(event.dataItem)
            }
        }
    }

    private fun decode(item: DataItem) {
        val bytes = DataMapItem.fromDataItem(item).dataMap.getByteArray(WearPaths.STATE_KEY) ?: return
        // An undecodable payload is another version's or a partial write: keep the last good state.
        WearJson.decodeState(bytes)?.let { _state.value = it }
    }

    override suspend fun send(command: WatchCommand): Boolean =
        try {
            val nodes = nodeClient.connectedNodes.await()
            // Nearby is the phone this watch is paired with; anything else is a second watch.
            val phone = nodes.firstOrNull { it.isNearby } ?: nodes.firstOrNull() ?: return false
            messageClient
                .sendMessage(phone.id, WearPaths.COMMAND, WearJson.encodeCommand(command))
                .await()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Unpaired, phone asleep, or the write failed: callers show "Phone not reachable".
            false
        }

    private companion object {
        const val TAG = "DataLayerPhoneLink"
        const val SCHEME = "wear"
    }
}
