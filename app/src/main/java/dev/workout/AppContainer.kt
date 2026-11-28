package dev.workout

import android.content.Context
import java.time.Clock

/** Manual dependency container. Created once in [App]. */
class AppContainer(context: Context) {
    private val appContext: Context = context.applicationContext

    val clock: Clock = Clock.systemUTC()
}
