package dev.workout.wear

import android.content.Context
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import dev.workout.wear.protocol.WearPaths
import kotlinx.coroutines.tasks.await

/**
 * Publishes through the Wear Data Layer: [WearPaths.STATE] as one DataItem whose DataMap holds the
 * encoded snapshot under [WearPaths.STATE_KEY]. The watch reads the same DataItem, so it needs no
 * pairing step beyond the phones' shared Google account and applicationId.
 *
 * Reaches the watch over Google Play services rather than the network stack, which is why the app still
 * declares no `INTERNET` permission.
 */
class DataLayerStateSink(context: Context) : WatchStateSink {

    private val dataClient = Wearable.getDataClient(context.applicationContext)

    override suspend fun publish(bytes: ByteArray) {
        val request = PutDataMapRequest.create(WearPaths.STATE).apply {
            dataMap.putByteArray(WearPaths.STATE_KEY, bytes)
        }.asPutDataRequest().setUrgent()
        // The whole snapshot is replaced each time; there is no incremental write to keep in sync.
        dataClient.putDataItem(request).await()
    }
}
