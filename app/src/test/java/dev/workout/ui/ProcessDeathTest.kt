package dev.workout.ui

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import dev.workout.testing.DatabaseTest
import dev.workout.testing.MainDispatcherRule
import dev.workout.testing.awaitUntil
import dev.workout.ui.editor.RoutineEditorViewModel
import dev.workout.ui.finish.FinishViewModel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Unsaved edits survive the process being killed: a new ViewModel built with the same
 * SavedStateHandle (as Android restores it) shows them instead of the stored values.
 */
@RunWith(RobolectricTestRunner::class)
class ProcessDeathTest : DatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun routineEditorRestoresTheUnsavedDraft() = runTest {
        val push = push()
        val saved = SavedStateHandle()
        val vm = RoutineEditorViewModel(push.id, routineRepository, sessionRepository, saved)
        vm.uiState.test {
            val loaded = awaitUntil { !it.loading }
            vm.onNameChange("Push day")
            vm.onRepsChange(loaded.exercises[0].key, 5)
            vm.onAddExercise()
            awaitUntil { it.exercises.size == 6 }
            cancelAndIgnoreRemainingEvents()
        }

        RoutineEditorViewModel(push.id, routineRepository, sessionRepository, saved).uiState.test {
            val restored = awaitUntil { !it.loading }
            assertEquals("Push day", restored.name)
            assertEquals(5, restored.exercises[0].reps)
            assertEquals(6, restored.exercises.size)
            assertTrue(restored.dirty)
            cancelAndIgnoreRemainingEvents()
        }
        // Nothing was written to the database.
        assertEquals("Push", routineRepository.getRoutine(push.id)!!.name)
    }

    @Test
    fun finishRestoresEditedNextTimeValues() = runTest {
        val routine = push()
        val session = sessionRepository.startSession(routine.id)
        val bench = routine.exercises[0]
        val saved = SavedStateHandle()
        val vm = FinishViewModel(session.id, sessionRepository, routineRepository, backgroundScope, saved)
        vm.uiState.test {
            awaitUntil { !it.loading }
            vm.onWeightStep(bench.id, 1)
            vm.onSetsStep(bench.id, 1)
            awaitUntil { it.items[0].sets == bench.targetSets + 1 }
            cancelAndIgnoreRemainingEvents()
        }

        FinishViewModel(session.id, sessionRepository, routineRepository, backgroundScope, saved).uiState.test {
            val restored = awaitUntil { !it.loading }.items[0]
            assertEquals(bench.targetSets + 1, restored.sets)
            assertEquals(bench.targetWeight + 5.0, restored.weight, 0.0)
            assertEquals(bench.targetReps, restored.reps)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
