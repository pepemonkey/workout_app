package dev.workout.data

import dev.workout.domain.model.ExerciseDraft
import dev.workout.domain.model.ExerciseKind
import dev.workout.domain.model.Routine
import dev.workout.domain.model.RoutineDraft
import dev.workout.testing.DatabaseTest
import dev.workout.testing.rawRow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SwimRepositoryTest : DatabaseTest() {

    /** A swim draft as the editor sends it: sets are irrelevant, so the caller's value is wrong on purpose. */
    private fun swimDraft(
        id: String? = null,
        targetSets: Int = 3,
        targetReps: Int = 10,
        targetIntervalSec: Int = 100,
        targetYards: Int = 100,
    ) = ExerciseDraft(
        id = id,
        name = "Freestyle",
        targetSets = targetSets,
        targetReps = targetReps,
        targetWeight = 0.0,
        kind = ExerciseKind.SWIM,
        targetIntervalSec = targetIntervalSec,
        targetYards = targetYards,
    )

    private suspend fun swimRoutine(): Routine = routineRepository.createRoutine(
        RoutineDraft("Pool", listOf(swimDraft())),
    )

    @Test
    fun createRoutineSavesSwimTargets() = runTest {
        val swim = swimRoutine().exercises.single()

        assertEquals(ExerciseKind.SWIM, swim.kind)
        // Swim is one entry per session, whatever the draft asked for.
        assertEquals(1, swim.targetSets)
        assertEquals(10, swim.targetReps)
        assertEquals(100, swim.targetYards)
        assertEquals(100, swim.targetIntervalSec)
        assertEquals("SWIM", db.rawRow("exercise", swim.id)["kind"])
    }

    @Test
    fun updateRoutineChangesSwimTargets() = runTest {
        val routine = swimRoutine()
        val swim = routine.exercises.single()
        clock.advanceMillis(1_000)

        val updated = routineRepository.updateRoutine(
            routine.id,
            RoutineDraft(
                "Pool",
                listOf(swimDraft(id = swim.id, targetSets = 4, targetIntervalSec = 60, targetYards = 50)),
            ),
        )

        val changed = updated.exercises.single()
        assertEquals(swim.id, changed.id)
        assertEquals(ExerciseKind.SWIM, changed.kind)
        assertEquals(1, changed.targetSets)
        assertEquals(10, changed.targetReps)
        assertEquals(50, changed.targetYards)
        assertEquals(60, changed.targetIntervalSec)
        assertEquals(clock.millis(), db.rawRow("exercise", swim.id).updatedAt)
    }

    @Test
    fun negativeYardsAreRejected() = runTest {
        val bad = RoutineDraft("Pool", listOf(swimDraft(targetYards = -25)))
        assertEquals(listOf("Yards can't be negative."), bad.problems())

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { routineRepository.createRoutine(bad) }
        }
    }
}
