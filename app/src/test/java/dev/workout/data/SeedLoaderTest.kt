package dev.workout.data

import dev.workout.testing.DatabaseTest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SeedLoaderTest : DatabaseTest() {

    @Test
    fun firstRunInsertsEveryRoutineAndExerciseFromJson() = runTest {
        assertTrue(seedLoader.seedIfNeeded())

        val routines = routineRepository.observeRoutines().first()
        assertEquals(listOf("Push", "Legs"), routines.map { it.name })
        assertEquals(listOf(0, 1), routines.map { it.sortOrder })

        val push = routines[0].exercises
        assertEquals(
            listOf("Bench press", "Overhead press", "Incline dumbbell press", "Lateral raise", "Triceps pushdown"),
            push.map { it.name },
        )
        assertEquals(listOf(8, 8, 10, 12, 12), push.map { it.targetReps })
        assertEquals(listOf(135.0, 85.0, 50.0, 15.0, 50.0), push.map { it.targetWeight })
        assertTrue(push.all { it.targetSets == 3 })

        val legs = routines[1].exercises
        assertEquals(
            listOf("Squat", "Romanian deadlift", "Leg press", "Leg curl", "Calf raise"),
            legs.map { it.name },
        )
        assertEquals(listOf(5, 8, 10, 12, 15), legs.map { it.targetReps })
        assertEquals(listOf(185.0, 135.0, 270.0, 80.0, 135.0), legs.map { it.targetWeight })
        assertTrue(legs.all { it.targetSets == 3 })

        // IDs are UUID strings.
        (routines.map { it.id } + routines.flatMap { r -> r.exercises.map { it.id } }).forEach {
            java.util.UUID.fromString(it)
        }
    }

    @Test
    fun secondRunInsertsNothing() = runTest {
        assertTrue(seedLoader.seedIfNeeded())
        val before = routineRepository.observeRoutines().first()

        assertFalse(seedLoader.seedIfNeeded())

        val after = routineRepository.observeRoutines().first()
        assertEquals(before, after)
        assertEquals(2, db.routineDao().countAllRoutinesIncludingDeleted())
        assertEquals(10, after.sumOf { it.exercises.size })
    }

    @Test
    fun seedingIsSkippedWhenOnlySoftDeletedRoutinesExist() = runTest {
        seedLoader.seedIfNeeded()
        val dao = db.routineDao()
        routineRepository.observeRoutines().first().forEach {
            dao.updateRoutine(dao.getRoutine(it.id)!!.copy(deletedAt = 1L, updatedAt = 1L))
        }

        assertFalse(seedLoader.seedIfNeeded())
        assertEquals(2, dao.countAllRoutinesIncludingDeleted())
    }
}
