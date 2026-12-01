package dev.workout.wear

import android.content.Context
import dev.workout.wear.data.DataLayerPhoneLink
import dev.workout.wear.data.PhoneLink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Manual dependency container. Created once in [WearApp]. */
class WearContainer(context: Context) {

    /**
     * Lives as long as the process. Main rather than Default because the Data Layer callbacks arrive on
     * the main thread and [state] is what the screens collect.
     */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val phoneLink: PhoneLink by lazy { DataLayerPhoneLink(context.applicationContext, appScope) }
}
