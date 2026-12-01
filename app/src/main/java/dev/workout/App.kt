package dev.workout

import android.app.Application
import kotlinx.coroutines.launch

class App : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // First launch: load the bundled routines. Skipped if any routine already exists.
        container.applicationScope.launch { container.seedLoader.seedIfNeeded() }
        // The watch only ever sees what the phone pushes, so this runs for as long as the process does.
        container.watchStatePublisher.start(container.applicationScope)
    }
}
