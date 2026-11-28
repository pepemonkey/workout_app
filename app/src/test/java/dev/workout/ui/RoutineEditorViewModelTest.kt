package dev.workout.ui

import app.cash.turbine.test
import dev.workout.testing.DatabaseTest
import dev.workout.testing.MainDispatcherRule
import dev.workout.testing.awaitUntil
import dev.workout.ui.editor.RoutineEditorViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RoutineEditorViewModelTest : DatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun editor(routineId: String?) =
        RoutineEditorViewModel(routineId, routineRepository, sessionRepository)

    @Test
    fun loadsExistingRoutine() = runTest {
        val push = push()
        editor(push.id).uiState.test {
            val state = awaitUntil { !it.loading }
            assertFalse(state.isNew)
            assertEquals("Push", state.name)
            assertEquals(push.exercises.map { it.id }, state.exercises.map { it.id })
            assertEquals(push.exercises.map { it.targetWeight }, state.exercises.map { it.weight })
            assertFalse(state.dirty)
            assertFalse(state.locked)
            assertTrue(state.canSave)
            assertTrue(state.canDelete)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun editAddRemoveMoveAndSave() = runTest {
        val push = push()
        val vm = editor(push.id)
        vm.uiState.test {
            val loaded = awaitUntil { !it.loading }
            val (bench, ohp) = loaded.exercises

            vm.onNameChange("Push day")
            vm.onSetsStep(bench.key, 1)
            vm.onRepsChange(bench.key, 6)
            vm.onWeightStep(bench.key, 1)
            vm.onMoveDown(bench.key) // bench now second
            vm.onRemoveExercise(loaded.exercises[3].key) // lateral raise
            vm.onAddExercise()
            val added = awaitUntil { it.exercises.size == 5 && it.exercises.last().id == null }
            // A blank new exercise makes the draft invalid until it has a name.
            assertFalse(added.canSave)
            assertTrue(added.problems.isNotEmpty())
            vm.onExerciseNameChange(added.exercises.last().key, "Dips")

            val ready = awaitUntil { it.canSave && it.exercises.last().name == "Dips" }
            assertTrue(ready.dirty)
            assertEquals(listOf(ohp.key, bench.key), ready.exercises.take(2).map { it.key })

            vm.onSave()
            awaitUntil { it.close }
            cancelAndIgnoreRemainingEvents()
        }

        val saved = routineRepository.getRoutine(push.id)!!
        assertEquals("Push day", saved.name)
        assertEquals(
            listOf("Overhead press", "Bench press", "Incline dumbbell press", "Triceps pushdown", "Dips"),
            saved.exercises.map { it.name },
        )
        with(saved.exercises[1]) {
            assertEquals(push.exercises[0].id, id)
            assertEquals(4, targetSets)
            assertEquals(6, targetReps)
            assertEquals(140.0, targetWeight, 0.0)
        }
        with(saved.exercises[4]) {
            assertEquals(RoutineEditorViewModel.DEFAULT_SETS, targetSets)
            assertEquals(RoutineEditorViewModel.DEFAULT_REPS, targetReps)
            assertEquals(0.0, targetWeight, 0.0)
        }
    }

    @Test
    fun createNewRoutine() = runTest {
        seed()
        val vm = editor(null)
        vm.uiState.test {
            val empty = awaitUntil { !it.loading }
            assertTrue(empty.isNew)
            assertFalse(empty.canSave)
            assertFalse(empty.canDelete)

            vm.onNameChange("Pull")
            vm.onAddExercise()
            val row = awaitUntil { it.exercises.size == 1 }.exercises.single()
            vm.onExerciseNameChange(row.key, "Row")
            awaitUntil { it.canSave }
            vm.onSave()
            awaitUntil { it.close }
            cancelAndIgnoreRemainingEvents()
        }
        val routines = routineRepository.observeRoutines().first()
        assertEquals(listOf("Push", "Legs", "Pull"), routines.map { it.name })
        assertEquals(listOf("Row"), routines[2].exercises.map { it.name })
    }

    @Test
    fun backWithUnsavedChangesAsksBeforeDiscarding() = runTest {
        val push = push()
        val vm = editor(push.id)
        vm.uiState.test {
            awaitUntil { !it.loading }
            // No changes: back just closes.
            vm.onBack()
            awaitUntil { it.close }
            vm.onClosed()
            awaitUntil { !it.close }

            vm.onNameChange("Changed")
            awaitUntil { it.dirty }
            vm.onBack()
            awaitUntil { it.showDiscardConfirm && !it.close }
            vm.onDiscardDismiss()
            awaitUntil { !it.showDiscardConfirm }

            vm.onBack()
            awaitUntil { it.showDiscardConfirm }
            vm.onDiscardConfirm()
            awaitUntil { it.close }
            cancelAndIgnoreRemainingEvents()
        }
        // Discarded: nothing was written.
        assertEquals(push, routineRepository.getRoutine(push.id))
    }

    @Test
    fun undoingAnEditClearsDirty() = runTest {
        val push = push()
        val vm = editor(push.id)
        vm.uiState.test {
            awaitUntil { !it.loading }
            vm.onNameChange("X")
            awaitUntil { it.dirty }
            vm.onNameChange("Push")
            awaitUntil { !it.dirty }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun deleteAsksThenSoftDeletes() = runTest {
        val (push, legs) = seed()
        val vm = editor(push.id)
        vm.uiState.test {
            awaitUntil { !it.loading }
            vm.onDeleteClick()
            awaitUntil { it.showDeleteConfirm }
            vm.onDeleteDismiss()
            awaitUntil { !it.showDeleteConfirm }
            assertEquals(push, routineRepository.getRoutine(push.id))

            vm.onDeleteClick()
            awaitUntil { it.showDeleteConfirm }
            vm.onDeleteConfirm()
            awaitUntil { it.close }
            cancelAndIgnoreRemainingEvents()
        }
        assertNull(routineRepository.getRoutine(push.id))
        assertEquals(listOf(legs.id), routineRepository.observeRoutines().first().map { it.id })
    }

    @Test
    fun routineWithWorkoutInProgressIsReadOnly() = runTest {
        val push = push()
        sessionRepository.startSession(push.id)
        val vm = editor(push.id)
        vm.uiState.test {
            val state = awaitUntil { !it.loading }
            assertTrue(state.locked)
            assertFalse(state.canSave)
            assertFalse(state.canDelete)

            vm.onNameChange("Changed")
            vm.onAddExercise()
            vm.onDeleteClick()
            vm.onSave()
            vm.onBack() // no unsaved-changes prompt: nothing could change
            val after = awaitUntil { it.close }
            assertEquals("Push", after.name)
            assertEquals(5, after.exercises.size)
            assertFalse(after.showDeleteConfirm)
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(push, routineRepository.getRoutine(push.id))
    }

    @Test
    fun missingRoutineShowsNotFound() = runTest {
        seed()
        editor("missing").uiState.test {
            val state = awaitUntil { !it.loading }
            assertTrue(state.notFound)
            assertFalse(state.canSave)
            assertFalse(state.canDelete)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
