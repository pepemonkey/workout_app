package dev.workout.ui

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import dev.workout.domain.model.ExerciseDraft
import dev.workout.domain.model.ExerciseKind
import dev.workout.domain.model.Routine
import dev.workout.domain.model.RoutineDraft
import dev.workout.domain.model.Session
import dev.workout.domain.model.SessionStatus
import dev.workout.testing.DatabaseTest
import dev.workout.testing.MainDispatcherRule
import dev.workout.testing.awaitUntil
import dev.workout.ui.finish.FinishViewModel
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SwimFinishViewModelTest : DatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var routine: Routine
    private lateinit var session: Session

    /** One swim exercise: Freestyle, 10 × 100 yd @ 1:40, nothing logged. */
    private suspend fun pool(): Routine = routineRepository.createRoutine(
        RoutineDraft(
            "Pool",
            listOf(
                ExerciseDraft(
                    null,
                    "Freestyle",
                    1,
                    10,
                    0.0,
                    ExerciseKind.SWIM,
                    targetIntervalSec = 100,
                    targetYards = 100,
                ),
            ),
        ),
    )

    private suspend fun TestScope.setUp(savedState: SavedStateHandle = SavedStateHandle()): FinishViewModel {
        routine = pool()
        session = sessionRepository.startSession(routine.id)
        return FinishViewModel(session.id, sessionRepository, routineRepository, backgroundScope, savedState)
    }

    @Test
    fun loadsSwimNextTimeFromTargets() = runTest {
        val vm = setUp()
        val swim = routine.exercises[0]
        vm.uiState.test {
            val item = awaitUntil { !it.loading }.items[0]
            with(item) {
                assertEquals(swim.id, exerciseId)
                assertEquals("Freestyle", name)
                assertEquals(ExerciseKind.SWIM, kind)
                assertEquals(0, checkedSets)
                assertEquals(1, totalSets)
                // "Next time" starts at the current targets.
                assertEquals(1, sets)
                assertEquals(10, reps)
                assertEquals(100, yards)
                assertEquals(100, intervalSec)
            }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun stepsAndChanges() = runTest {
        val vm = setUp()
        val swim = routine.exercises[0].id
        vm.uiState.test {
            awaitUntil { !it.loading }

            vm.onIntervalStep(swim, 1) // 1:40 target → 1:45
            assertEquals(105, awaitUntil { it.items[0].intervalSec == 105 }.items[0].intervalSec)

            vm.onYardsStep(swim, -1) // 100 → 75
            assertEquals(75, awaitUntil { it.items[0].yards == 75 }.items[0].yards)

            vm.onYardsChange(swim, -5) // typed below zero
            assertEquals(0, awaitUntil { it.items[0].yards == 0 }.items[0].yards)

            vm.onIntervalChange(swim, 90) // typed "1:30"
            assertEquals(90, awaitUntil { it.items[0].intervalSec == 90 }.items[0].intervalSec)

            vm.onIntervalChange(swim, -1)
            assertEquals(0, awaitUntil { it.items[0].intervalSec == 0 }.items[0].intervalSec)

            vm.onIntervalStep(swim, 19)
            assertEquals(95, awaitUntil { it.items[0].intervalSec == 95 }.items[0].intervalSec)

            vm.onIntervalStep(swim, -20) // stepping past zero stops there
            assertEquals(0, awaitUntil { it.items[0].intervalSec == 0 }.items[0].intervalSec)

            vm.onYardsStep(swim, 1) // steps continue from the edited value
            vm.onRepsStep(swim, 2) // the swim count is the reps field
            val edited = awaitUntil { it.items[0].reps == 12 }
            assertEquals(25, edited.items[0].yards)
            cancelAndIgnoreRemainingEvents()
        }
        // Nothing is written to the targets before Save.
        assertEquals(routine, routineRepository.getRoutine(routine.id))
    }

    @Test
    fun saveWritesSwimTargets() = runTest {
        val vm = setUp()
        val swim = routine.exercises[0].id
        vm.uiState.test {
            awaitUntil { !it.loading }
            vm.onRepsChange(swim, 12)
            vm.onYardsChange(swim, 50)
            vm.onIntervalChange(swim, 95)
            awaitUntil { it.items[0].reps == 12 && it.items[0].yards == 50 && it.items[0].intervalSec == 95 }

            vm.onSave()
            awaitUntil { it.saved }
            cancelAndIgnoreRemainingEvents()
        }

        assertEquals(SessionStatus.COMPLETED, sessionRepository.getSession(session.id)!!.status)
        with(routineRepository.getRoutine(routine.id)!!.exercises[0]) {
            assertEquals(12, targetReps)
            assertEquals(50, targetYards)
            assertEquals(95, targetIntervalSec)
            // A swim exercise stays a single entry with no weight or cardio targets.
            assertEquals(1, targetSets)
            assertEquals(0.0, targetWeight, 0.0)
            assertEquals(0, targetDurationSec)
        }
    }

    @Test
    fun swimNextTimeSurvivesProcessDeath() = runTest {
        val saved = SavedStateHandle()
        val vm = setUp(saved)
        val swim = routine.exercises[0].id
        vm.uiState.test {
            awaitUntil { !it.loading }
            vm.onIntervalChange(swim, 90)
            vm.onYardsChange(swim, 50)
            awaitUntil { it.items[0].intervalSec == 90 && it.items[0].yards == 50 }
            cancelAndIgnoreRemainingEvents()
        }

        FinishViewModel(session.id, sessionRepository, routineRepository, backgroundScope, saved).uiState.test {
            val restored = awaitUntil { !it.loading }.items[0]
            assertEquals(90, restored.intervalSec)
            assertEquals(50, restored.yards)
            // Untouched values come back from the stored targets.
            assertEquals(10, restored.reps)
            cancelAndIgnoreRemainingEvents()
        }
        // Nothing was written to the targets.
        assertEquals(routine, routineRepository.getRoutine(routine.id))
    }
}
