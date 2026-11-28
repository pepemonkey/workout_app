package dev.workout.testing

import androidx.room.Room
import dev.workout.data.local.AppDatabase
import dev.workout.data.repository.RoomRoutineRepository
import dev.workout.data.repository.RoomSessionRepository
import dev.workout.data.seed.SeedLoader
import dev.workout.domain.model.Routine
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Before
import org.robolectric.RuntimeEnvironment

/** Base for tests that run against an in-memory Room database (Robolectric on the JVM). */
abstract class DatabaseTest {
    protected val clock = MutableClock()
    protected lateinit var db: AppDatabase
    protected lateinit var routineRepository: RoomRoutineRepository
    protected lateinit var sessionRepository: RoomSessionRepository
    protected lateinit var seedLoader: SeedLoader

    @Before
    fun openDatabase() {
        val context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        routineRepository = RoomRoutineRepository(db, clock)
        sessionRepository = RoomSessionRepository(db, clock)
        seedLoader = SeedLoader(routineRepository) {
            context.assets.open(SeedLoader.ASSET_NAME).bufferedReader().use { it.readText() }
        }
    }

    @After
    fun closeDatabase() {
        db.close()
    }

    /** Seeds the bundled routines and returns them. */
    protected suspend fun seed(): List<Routine> {
        seedLoader.seedIfNeeded()
        return routineRepository.observeRoutines().first()
    }

    protected suspend fun push(): Routine = seed().first { it.name == "Push" }
}
