package dev.workout.ui

import app.cash.turbine.test
import dev.workout.domain.model.ExerciseDraft
import dev.workout.domain.model.ExerciseKind
import dev.workout.domain.model.LoggedField
import dev.workout.domain.model.Routine
import dev.workout.domain.model.RoutineDraft
import dev.workout.domain.model.Session
import dev.workout.testing.DatabaseTest
import dev.workout.testing.MainDispatcherRule
import dev.workout.testing.awaitUntil
import dev.workout.ui.session.SessionViewModel
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SwimSessionViewModelTest : DatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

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

    private suspend fun TestScope.setUp(): Pair<Session, SessionViewModel> {
        val session = sessionRepository.startSession(pool().id)
        return session to SessionViewModel(session.id, sessionRepository, backgroundScope)
    }

    @Test
    fun uiStateShowsSwimEntry() = runTest {
        val (session, vm) = setUp()
        vm.uiState.test {
            val state = awaitUntil { !it.loading }
            assertEquals(1, state.exercises.size)
            assertEquals(ExerciseKind.SWIM, state.exercises[0].kind)
            assertEquals(1, state.exercises[0].sets.size)
            val set = state.exercises[0].sets[0]
            assertEquals(session.exercises[0].sets[0].id, set.id)
            assertEquals(10, set.targetReps)
            assertEquals(100, set.targetYards)
            assertEquals(100, set.targetIntervalSec)
            assertNull(set.reps)
            assertNull(set.intervalSec)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun intervalStepStartsFromTarget() = runTest {
        val (session, vm) = setUp()
        val entry = session.exercises[0].sets[0]
        vm.uiState.test {
            awaitUntil { !it.loading }
            vm.onIntervalStep(entry.id, 1) // 1:40 target → 1:45
            val up = awaitUntil { it.exercises[0].sets[0].intervalSec != null }
            assertEquals(105, up.exercises[0].sets[0].intervalSec)

            vm.onIntervalStep(entry.id, -1)
            vm.onIntervalStep(entry.id, -1) // continues from the stored value, not the target
            val down = awaitUntil { it.exercises[0].sets[0].intervalSec == 95 }
            assertEquals(95, down.exercises[0].sets[0].intervalSec)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun onIntervalChangeSaves() = runTest {
        val (session, vm) = setUp()
        val entry = session.exercises[0].sets[0]
        vm.uiState.test {
            awaitUntil { !it.loading }
            vm.onIntervalChange(entry.id, 110) // typed "1:50"
            val typed = awaitUntil { it.exercises[0].sets[0].intervalSec == 110 }
            assertNull(typed.exercises[0].sets[0].reps)
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(110, sessionRepository.getSession(session.id)!!.exercises[0].sets[0].intervalSec)
    }

    @Test
    fun countStepStartsFromTarget() = runTest {
        val (session, vm) = setUp()
        val entry = session.exercises[0].sets[0]
        vm.uiState.test {
            awaitUntil { !it.loading }
            vm.onRepsStep(entry.id, -1) // 10 target → 9
            val down = awaitUntil { it.exercises[0].sets[0].reps != null }
            assertEquals(9, down.exercises[0].sets[0].reps)

            vm.onRepsStep(entry.id, 1)
            awaitUntil { it.exercises[0].sets[0].reps == 10 }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun clearInterval() = runTest {
        val (session, vm) = setUp()
        val entry = session.exercises[0].sets[0]
        vm.uiState.test {
            awaitUntil { !it.loading }
            vm.onIntervalChange(entry.id, 110)
            awaitUntil { it.exercises[0].sets[0].intervalSec == 110 }

            vm.onClear(entry.id, LoggedField.INTERVAL)
            val cleared = awaitUntil { it.exercises[0].sets[0].intervalSec == null }
            assertNull(cleared.exercises[0].sets[0].intervalSec)
            assertEquals(100, cleared.exercises[0].sets[0].targetIntervalSec)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun checkFillsFromTarget() = runTest {
        val (session, vm) = setUp()
        val entry = session.exercises[0].sets[0]
        vm.uiState.test {
            awaitUntil { !it.loading }
            vm.onCheckedChange(entry.id, true)
            val checked = awaitUntil { it.exercises[0].sets[0].completed }.exercises[0]
            assertEquals(10, checked.sets[0].reps)
            assertEquals(100, checked.sets[0].intervalSec)
            assertTrue(checked.isDone)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
