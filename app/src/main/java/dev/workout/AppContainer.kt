package dev.workout

import android.content.Context
import dev.workout.data.local.AppDatabase
import dev.workout.data.repository.RoomRoutineRepository
import dev.workout.data.repository.RoomSessionRepository
import dev.workout.data.seed.SeedLoader
import dev.workout.domain.repository.RoutineRepository
import dev.workout.domain.repository.SessionRepository
import dev.workout.wear.DataLayerStateSink
import dev.workout.wear.WatchCommandHandler
import dev.workout.wear.WatchStatePublisher
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Manual dependency container. Created once in [App]. */
class AppContainer(context: Context) {
    private val appContext: Context = context.applicationContext

    /** Instants are stored as UTC epoch ms; the clock's zone is recorded on each session. */
    val clock: Clock = DeviceZoneClock

    /**
     * System time in the device's current zone. `Clock.systemDefaultZone()` would capture the zone once
     * at startup, so a session started after travelling would record the old zone until a restart.
     */
    private object DeviceZoneClock : Clock() {
        override fun getZone(): ZoneId = ZoneId.systemDefault()
        override fun withZone(zone: ZoneId): Clock = system(zone)
        override fun instant(): Instant = Instant.now()
        override fun millis(): Long = System.currentTimeMillis()
    }

    /** Lives as long as the process; used for work that must not be tied to a screen. */
    val applicationScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val database: AppDatabase by lazy { AppDatabase.build(appContext) }

    val routineRepository: RoutineRepository by lazy { RoomRoutineRepository(database, clock) }

    val sessionRepository: SessionRepository by lazy { RoomSessionRepository(database, clock) }

    val seedLoader: SeedLoader by lazy {
        SeedLoader(routineRepository) {
            appContext.assets.open(SeedLoader.ASSET_NAME).bufferedReader().use { it.readText() }
        }
    }

    val watchCommandHandler: WatchCommandHandler by lazy {
        WatchCommandHandler(routineRepository, sessionRepository)
    }

    val watchStatePublisher: WatchStatePublisher by lazy {
        WatchStatePublisher(routineRepository, sessionRepository, DataLayerStateSink(appContext))
    }
}
