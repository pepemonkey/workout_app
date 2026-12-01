package dev.workout.ui

import app.cash.turbine.test
import dev.workout.domain.model.ExerciseDraft
import dev.workout.domain.model.ExerciseKind
import dev.workout.domain.model.RoutineDraft
import dev.workout.testing.DatabaseTest
import dev.workout.testing.MainDispatcherRule
import dev.workout.testing.awaitUntil
import dev.workout.ui.editor.RoutineEditorViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SwimEditorViewModelTest : DatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun editor(routineId: String?) =
        RoutineEditorViewModel(routineId, routineRepository, sessionRepository)

    @Test
    fun switchingToSwimSetsOneSet() = runTest {
        val vm = editor(null)
        vm.uiState.test {
            awaitUntil { !it.loading }
            vm.onAddExercise()
            val added = awaitUntil { it.exercises.size == 1 }.exercises.single()
            assertEquals(RoutineEditorViewModel.DEFAULT_SETS, added.sets)

            vm.onKindChange(added.key, ExerciseKind.SWIM)
            val swim = awaitUntil { it.exercises.single().kind == ExerciseKind.SWIM }.exercises.single()
            assertEquals(RoutineDraft.MIN_SETS, swim.sets)
            // The weights targets stay on the row.
            assertEquals(RoutineEditorViewModel.DEFAULT_REPS, swim.reps)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun intervalAndYardsSteps() = runTest {
        val vm = editor(null)
        vm.uiState.test {
            awaitUntil { !it.loading }
            vm.onAddExercise()
            val key = awaitUntil { it.exercises.size == 1 }.exercises.single().key

            vm.onIntervalStep(key, -1) // already at the floor
            assertEquals(0, vm.uiState.value.exercises.single().intervalSec)
            vm.onIntervalStep(key, 1)
            vm.onIntervalStep(key, 1)
            assertEquals(10, awaitUntil { it.exercises.single().intervalSec == 10 }.exercises.single().intervalSec)

            vm.onYardsStep(key, 1)
            assertEquals(25, awaitUntil { it.exercises.single().yards == 25 }.exercises.single().yards)
            vm.onYardsChange(key, -10)
            assertEquals(0, awaitUntil { it.exercises.single().yards == 0 }.exercises.single().yards)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun onIntervalChangeSetsIntervalSeconds() = runTest {
        val vm = editor(null)
        vm.uiState.test {
            awaitUntil { !it.loading }
            vm.onAddExercise()
            val key = awaitUntil { it.exercises.size == 1 }.exercises.single().key

            vm.onIntervalChange(key, 100)
            assertEquals(100, awaitUntil { it.exercises.single().intervalSec == 100 }.exercises.single().intervalSec)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun savesSwimExercise() = runTest {
        val vm = editor(null)
        vm.uiState.test {
            awaitUntil { !it.loading }
            vm.onNameChange("Swim")
            vm.onAddExercise()
            val key = awaitUntil { it.exercises.size == 1 }.exercises.single().key
            vm.onExerciseNameChange(key, "Main set")
            vm.onKindChange(key, ExerciseKind.SWIM)
            vm.onRepsChange(key, 10)
            vm.onYardsChange(key, 100)
            vm.onIntervalChange(key, 100)
            val ready = awaitUntil { it.exercises.single().intervalSec == 100 }
            assertEquals(ExerciseKind.SWIM, ready.exercises.single().kind)
            assertTrue(ready.canSave)

            vm.onSave()
            awaitUntil { it.close }
            cancelAndIgnoreRemainingEvents()
        }
        val saved = routineRepository.observeRoutines().first().single()
        assertEquals("Swim", saved.name)
        with(saved.exercises.single()) {
            assertEquals("Main set", name)
            assertEquals(ExerciseKind.SWIM, kind)
            assertEquals(10, targetReps)
            assertEquals(100, targetYards)
            assertEquals(100, targetIntervalSec)
            assertEquals(1, targetSets)
        }
    }

    @Test
    fun editingLoadsSwimTargets() = runTest {
        val routine = routineRepository.createRoutine(
            RoutineDraft(
                "Pool",
                listOf(
                    ExerciseDraft(
                        id = null,
                        name = "Main set",
                        targetSets = 1,
                        targetReps = 10,
                        targetWeight = 0.0,
                        kind = ExerciseKind.SWIM,
                        targetIntervalSec = 60,
                        targetYards = 50,
                    ),
                ),
            ),
        )
        editor(routine.id).uiState.test {
            val state = awaitUntil { !it.loading }
            val row = state.exercises.single()
            assertEquals(ExerciseKind.SWIM, row.kind)
            assertEquals(50, row.yards)
            assertEquals(60, row.intervalSec)
            assertEquals(10, row.reps)
            assertEquals(1, row.sets)
            assertFalse(state.dirty)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
