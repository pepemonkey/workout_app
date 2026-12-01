package dev.workout.data

import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import dev.workout.data.local.ALL_MIGRATIONS
import dev.workout.data.local.AppDatabase
import dev.workout.data.repository.RoomRoutineRepository
import dev.workout.data.repository.RoomSessionRepository
import dev.workout.domain.model.ExerciseKind
import dev.workout.domain.model.SessionStatus
import dev.workout.testing.MutableClock
import dev.workout.testing.rawRow
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * Builds a real v1 database from the exported v1 schema, fills it with data, then opens it with the
 * current Room database and its migrations. Room validates the migrated schema against the entities
 * on open, so a migration that doesn't match the v2 schema fails here.
 */
@RunWith(RobolectricTestRunner::class)
class MigrationTest {

    private val context = RuntimeEnvironment.getApplication()
    private val dbName = "migration-test.db"

    @Before
    fun cleanUp() {
        context.deleteDatabase(dbName)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(dbName)
    }

    @Test
    fun migrate1To2KeepsLoggedValuesAndCopiesThemIntoTargets() = runTest {
        createDatabase(1) { db ->
            db.execSQL("INSERT INTO routine VALUES ('r1', 'Push', 0, 100, 100, NULL)")
            db.execSQL("INSERT INTO exercise VALUES ('e1', 'r1', 'Bench press', 0, 3, 8, 135.0, 100, 100, NULL)")
            db.execSQL(
                "INSERT INTO session VALUES ('s1', 'r1', 'Push', 'COMPLETED', 1000, 2000, " +
                    "'America/Chicago', 'note', 1000, 2000, NULL)",
            )
            db.execSQL("INSERT INTO session_exercise VALUES ('se1', 's1', 'e1', 'Bench press', 0, 1000, 1000, NULL)")
            // (id, sessionExerciseId, setNumber, reps, weight, completed, createdAt, updatedAt, deletedAt)
            db.execSQL("INSERT INTO session_set VALUES ('set1', 'se1', 1, 8, 135.0, 1, 1000, 1500, NULL)")
            db.execSQL("INSERT INTO session_set VALUES ('set2', 'se1', 2, 6, 140.0, 0, 1000, 1600, NULL)")
            db.execSQL("INSERT INTO session_set VALUES ('set3', 'se1', 3, 8, 135.0, 0, 1000, 1700, 1700)")
        }

        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(*ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            val set1 = db.rawRow("session_set", "set1")
            assertEquals(8L, set1["reps"])
            assertEquals(135.0, set1["weight"])
            assertEquals(8L, set1["targetReps"])
            assertEquals(135.0, set1["targetWeight"])
            assertEquals(1L, set1["completed"])
            assertEquals(1500L, set1.updatedAt)

            val set2 = db.rawRow("session_set", "set2")
            assertEquals(6L, set2["reps"])
            assertEquals(140.0, set2["weight"])
            assertEquals(6L, set2["targetReps"])
            assertEquals(140.0, set2["targetWeight"])

            // Soft-deleted rows are migrated as they were, still soft-deleted.
            assertEquals(1700L, db.rawRow("session_set", "set3").deletedAt)

            // Everything reads back through the repository layer's DAOs.
            val session = db.sessionDao().getSession("s1")!!
            assertEquals(SessionStatus.COMPLETED.name, session.status)
            assertEquals("note", session.notes)
            assertEquals(listOf("set1", "set2"), db.sessionDao().getSetsForSession("s1").map { it.id })
            val summary = db.sessionDao().observeCompletedSessionSummaries().first().single()
            assertEquals(1, summary.completedSets)
            assertEquals(2, summary.totalSets)
            assertEquals(135.0, db.routineDao().getExercise("e1")!!.targetWeight, 0.0)
        } finally {
            db.close()
        }
    }

    @Test
    fun migrate2To3KeepsDataAndAddsWeightsDefaults() = runTest {
        createDatabase(2) { db ->
            db.execSQL("INSERT INTO routine VALUES ('r1', 'Push', 0, 100, 100, NULL)")
            db.execSQL("INSERT INTO exercise VALUES ('e1', 'r1', 'Bench press', 0, 3, 8, 135.0, 100, 100, NULL)")
            db.execSQL(
                "INSERT INTO session VALUES ('s1', 'r1', 'Push', 'COMPLETED', 1000, 2000, " +
                    "'America/Chicago', 'note', 1000, 2000, NULL)",
            )
            db.execSQL("INSERT INTO session_exercise VALUES ('se1', 's1', 'e1', 'Bench press', 0, 1000, 1000, NULL)")
            // (id, sessionExerciseId, setNumber, reps, weight, targetReps, targetWeight, completed, createdAt, updatedAt, deletedAt)
            db.execSQL("INSERT INTO session_set VALUES ('set1', 'se1', 1, 7, 140.0, 8, 135.0, 1, 1000, 1500, NULL)")
            db.execSQL("INSERT INTO session_set VALUES ('set2', 'se1', 2, NULL, NULL, 8, 135.0, 0, 1000, 1600, NULL)")
        }

        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(*ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            val exercise = db.rawRow("exercise", "e1")
            assertEquals("Bench press", exercise["name"])
            assertEquals(3L, exercise["targetSets"])
            assertEquals(8L, exercise["targetReps"])
            assertEquals(135.0, exercise["targetWeight"])
            assertEquals("WEIGHTS", exercise["kind"])
            assertEquals(0L, exercise["targetDurationSec"])
            assertEquals(0.0, (exercise["targetDistance"] as Number).toDouble(), 0.0)
            assertEquals(100L, exercise.updatedAt)

            assertEquals("WEIGHTS", db.rawRow("session_exercise", "se1")["kind"])

            val set1 = db.rawRow("session_set", "set1")
            assertEquals(7L, set1["reps"])
            assertEquals(140.0, set1["weight"])
            assertEquals(8L, set1["targetReps"])
            assertEquals(135.0, set1["targetWeight"])
            assertEquals(0L, set1["targetDurationSec"])
            assertEquals(0.0, (set1["targetDistance"] as Number).toDouble(), 0.0)
            assertEquals(null, set1["durationSec"])
            assertEquals(null, set1["distance"])
            assertEquals(1500L, set1.updatedAt)
            assertEquals(null, db.rawRow("session_set", "set2")["reps"])

            // Reads back through the domain layer as a weights exercise.
            val routine = RoomRoutineRepository(db, MutableClock()).getRoutine("r1")!!
            assertEquals(ExerciseKind.WEIGHTS, routine.exercises.single().kind)
            val session = RoomSessionRepository(db, MutableClock()).getSession("s1")!!
            assertEquals("note", session.notes)
            assertEquals(ExerciseKind.WEIGHTS, session.exercises.single().kind)
            assertEquals(listOf(7, null), session.exercises.single().sets.map { it.reps })
        } finally {
            db.close()
        }
    }

    @Test
    fun migrate3To4KeepsCardioDataAndAddsZeroIncline() = runTest {
        createDatabase(3) { db ->
            db.execSQL("INSERT INTO routine VALUES ('r1', 'Cardio', 0, 100, 100, NULL)")
            db.execSQL(
                "INSERT INTO exercise (id, routineId, name, sortOrder, targetSets, targetReps, targetWeight, kind, " +
                    "targetDurationSec, targetDistance, createdAt, updatedAt, deletedAt) " +
                    "VALUES ('e1', 'r1', 'Run', 0, 1, 0, 0.0, 'CARDIO', 1800, 3.0, 100, 100, NULL)",
            )
            db.execSQL(
                "INSERT INTO session VALUES ('s1', 'r1', 'Cardio', 'COMPLETED', 1000, 2000, " +
                    "'America/Chicago', NULL, 1000, 2000, NULL)",
            )
            db.execSQL(
                "INSERT INTO session_exercise (id, sessionId, exerciseId, exerciseName, sortOrder, kind, createdAt, " +
                    "updatedAt, deletedAt) VALUES ('se1', 's1', 'e1', 'Run', 0, 'CARDIO', 1000, 1000, NULL)",
            )
            db.execSQL(
                "INSERT INTO session_set (id, sessionExerciseId, setNumber, reps, weight, targetReps, targetWeight, " +
                    "completed, createdAt, updatedAt, deletedAt, targetDurationSec, targetDistance, durationSec, " +
                    "distance) VALUES ('set1', 'se1', 1, NULL, NULL, 0, 0.0, 1, 1000, 1500, NULL, 1800, 3.0, 1710, 3.1)",
            )
        }

        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(*ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            val exercise = db.rawRow("exercise", "e1")
            assertEquals("CARDIO", exercise["kind"])
            assertEquals(1800L, exercise["targetDurationSec"])
            assertEquals(0.0, (exercise["targetIncline"] as Number).toDouble(), 0.0)
            assertEquals(100L, exercise.updatedAt)

            val set1 = db.rawRow("session_set", "set1")
            assertEquals(1710L, set1["durationSec"])
            assertEquals(3.1, set1["distance"])
            assertEquals(0.0, (set1["targetIncline"] as Number).toDouble(), 0.0)
            assertEquals(null, set1["incline"])
            assertEquals(1500L, set1.updatedAt)

            val session = RoomSessionRepository(db, MutableClock()).getSession("s1")!!
            val entry = session.exercises.single().sets.single()
            assertEquals(1710, entry.durationSec)
            assertEquals(null, entry.incline)
            assertEquals(0.0, RoomRoutineRepository(db, MutableClock()).getRoutine("r1")!!.exercises.single().targetIncline, 0.0)
        } finally {
            db.close()
        }
    }

    @Test
    fun migrate4To5KeepsDataAndAddsZeroSwimValues() = runTest {
        createDatabase(4) { db ->
            db.execSQL("INSERT INTO routine VALUES ('r1', 'Cardio', 0, 100, 100, NULL)")
            db.execSQL(
                "INSERT INTO exercise (id, routineId, name, sortOrder, targetSets, targetReps, targetWeight, kind, " +
                    "targetDurationSec, targetDistance, targetIncline, createdAt, updatedAt, deletedAt) " +
                    "VALUES ('e1', 'r1', 'Incline run', 0, 1, 0, 0.0, 'CARDIO', 1800, 3.0, 7.5, 100, 100, NULL)",
            )
            db.execSQL(
                "INSERT INTO session VALUES ('s1', 'r1', 'Cardio', 'COMPLETED', 1000, 2000, " +
                    "'America/Chicago', NULL, 1000, 2000, NULL)",
            )
            db.execSQL(
                "INSERT INTO session_exercise (id, sessionId, exerciseId, exerciseName, sortOrder, kind, createdAt, " +
                    "updatedAt, deletedAt) VALUES ('se1', 's1', 'e1', 'Incline run', 0, 'CARDIO', 1000, 1000, NULL)",
            )
            db.execSQL(
                "INSERT INTO session_set (id, sessionExerciseId, setNumber, reps, weight, targetReps, targetWeight, " +
                    "completed, createdAt, updatedAt, deletedAt, targetDurationSec, targetDistance, durationSec, " +
                    "distance, targetIncline, incline) " +
                    "VALUES ('set1', 'se1', 1, NULL, NULL, 0, 0.0, 1, 1000, 1500, NULL, 1800, 3.0, 1710, 3.1, 7.5, 6.0)",
            )
        }

        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(*ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            // Pre-swim values survived.
            val exercise = db.rawRow("exercise", "e1")
            assertEquals("CARDIO", exercise["kind"])
            assertEquals(1800L, exercise["targetDurationSec"])
            assertEquals(3.0, exercise["targetDistance"])
            assertEquals(7.5, exercise["targetIncline"])
            assertEquals(100L, exercise.updatedAt)

            val set1 = db.rawRow("session_set", "set1")
            assertEquals(1710L, set1["durationSec"])
            assertEquals(3.1, set1["distance"])
            assertEquals(6.0, set1["incline"])
            assertEquals(1500L, set1.updatedAt)

            // Existing rows got the zero swim defaults, and an interval that was never logged.
            assertEquals(0L, exercise["targetIntervalSec"])
            assertEquals(0L, exercise["targetYards"])
            assertEquals(0L, set1["targetIntervalSec"])
            assertEquals(0L, set1["targetYards"])
            assertEquals(null, set1["intervalSec"])

            // And they read back as zeroes through the domain layer.
            val loaded = RoomRoutineRepository(db, MutableClock()).getRoutine("r1")!!.exercises.single()
            assertEquals(ExerciseKind.CARDIO, loaded.kind)
            assertEquals(7.5, loaded.targetIncline, 0.0)
            assertEquals(0, loaded.targetIntervalSec)
            assertEquals(0, loaded.targetYards)

            val entry = RoomSessionRepository(db, MutableClock()).getSession("s1")!!.exercises.single().sets.single()
            assertEquals(6.0, entry.incline!!, 0.0)
            assertEquals(0, entry.targetIntervalSec)
            assertEquals(0, entry.targetYards)
            assertEquals(null, entry.intervalSec)
        } finally {
            db.close()
        }
    }

    /** Creates the database exactly as the exported schema [version] describes it, then runs [fill]. */
    private fun createDatabase(version: Int, fill: (SupportSQLiteDatabase) -> Unit) {
        val schema = Json.parseToJsonElement(schemaFile(version).readText()).jsonObject["database"]!!.jsonObject
        val statements = buildList {
            schema["entities"]!!.jsonArray.forEach { entity ->
                entity as JsonObject
                val table = entity["tableName"]!!.jsonPrimitive.content
                add(entity["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                entity["indices"]?.jsonArray?.forEach { index ->
                    add(index.jsonObject["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                }
            }
            schema["setupQueries"]!!.jsonArray.forEach { add(it.jsonPrimitive.content) }
        }
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(
                    object : SupportSQLiteOpenHelper.Callback(version) {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            statements.forEach(db::execSQL)
                        }

                        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) =
                            Unit
                    },
                )
                .build(),
        )
        helper.writableDatabase.use(fill)
        helper.close()
    }

    private fun schemaFile(version: Int): File {
        // Gradle runs unit tests from the module directory.
        val file = File("schemas/dev.workout.data.local.AppDatabase/$version.json")
        check(file.exists()) { "Missing exported schema ${file.absolutePath}" }
        return file
    }
}
