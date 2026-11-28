package dev.workout.ui

import app.cash.turbine.test
import dev.workout.domain.model.ExerciseDraft
import dev.workout.domain.model.ExerciseKind
import dev.workout.domain.model.Routine
import dev.workout.domain.model.RoutineDraft
import dev.workout.testing.DatabaseTest
import dev.workout.testing.MainDispatcherRule
import dev.workout.testing.awaitUntil
import dev.workout.ui.editor.RoutineEditorViewModel
import dev.workout.ui.finish.FinishViewModel
import dev.workout.ui.session.SessionViewModel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CardioViewModelTest : DatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private suspend fun mixed(): Routine = routineRepository.createRoutine(
        RoutineDraft(
            "Mixed",
            listOf(
                ExerciseDraft(null, "Bench press", 3, 8, 135.0),
                ExerciseDraft(null, "Run", 1, 0, 0.0, ExerciseKind.CARDIO, 30 * 60, 3.0),
            ),
        ),
    )

    // Session

    @Test
    fun sessionShowsCardioEntryAndStepsFromTheTarget() = runTest {
        val session = sessionRepository.startSession(mixed().id)
        val vm = SessionViewModel(session.id, sessionRepository, backgroundScope)
        val entry = session.exercises[1].sets.single()
        vm.uiState.test {
            val loaded = awaitUntil { !it.loading }
            assertEquals(ExerciseKind.CARDIO, loaded.exercises[1].kind)
            assertEquals(1, loaded.exercises[1].sets.size)

            vm.onDurationStep(entry.id, 1) // 30:00 target → 31:00
            vm.onDistanceStep(entry.id, -1) // 3 mi target → 2.9
            val stepped = awaitUntil { it.exercises[1].sets[0].distance != null && it.exercises[1].sets[0].durationSec != null }
            assertEquals(31 * 60, stepped.exercises[1].sets[0].durationSec)
            assertEquals(2.9, stepped.exercises[1].sets[0].distance!!, 0.0)

            vm.onDurationChange(entry.id, 28 * 60 + 15)
            vm.onDistanceChange(entry.id, 3.14159)
            val typed = awaitUntil { it.exercises[1].sets[0].durationSec == 28 * 60 + 15 && it.exercises[1].sets[0].distance == 3.14 }
            assertNull(typed.exercises[1].sets[0].reps)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun sessionCheckingEmptyCardioEntryFillsFromTarget() = runTest {
        val session = sessionRepository.startSession(mixed().id)
        val vm = SessionViewModel(session.id, sessionRepository, backgroundScope)
        val entry = session.exercises[1].sets.single()
        vm.uiState.test {
            awaitUntil { !it.loading }
            vm.onCheckedChange(entry.id, true)
            val checked = awaitUntil { it.exercises[1].sets[0].completed }.exercises[1]
            assertEquals(30 * 60, checked.sets[0].durationSec)
            assertEquals(3.0, checked.sets[0].distance!!, 0.0)
            assertTrue(checked.isDone)
            cancelAndIgnoreRemainingEvents()
        }
    }

    // Finish

    @Test
    fun finishDefaultsToCardioTargetsAndSavesEdits() = runTest {
        val routine = mixed()
        val session = sessionRepository.startSession(routine.id)
        sessionRepository.updateSetDuration(session.exercises[1].sets.single().id, 27 * 60)
        val vm = FinishViewModel(session.id, sessionRepository, routineRepository, backgroundScope)
        val runId = routine.exercises[1].id
        vm.uiState.test {
            val state = awaitUntil { !it.loading }
            with(state.items[1]) {
                assertEquals(ExerciseKind.CARDIO, kind)
                // Defaults are the current targets, whatever was logged.
                assertEquals(30 * 60, durationSec)
                assertEquals(3.0, distance, 0.0)
                assertEquals(27 * 60, logged.single().durationSec)
            }

            vm.onDurationStep(runId, 2)
            vm.onDistanceChange(runId, 3.25)
            vm.onDistanceStep(runId, 1)
            val edited = awaitUntil { it.items[1].distance == 3.35 }
            assertEquals(32 * 60, edited.items[1].durationSec)

            vm.onSave()
            awaitUntil { it.saved }
            cancelAndIgnoreRemainingEvents()
        }
        val (bench, run) = routineRepository.getRoutine(routine.id)!!.exercises
        assertEquals(32 * 60, run.targetDurationSec)
        assertEquals(3.35, run.targetDistance, 0.0)
        assertEquals(1, run.targetSets)
        assertEquals(routine.exercises[0], bench)
    }

    // Editor

    @Test
    fun editorSwitchesKindAndSavesCardioTargets() = runTest {
        val routine = mixed()
        val vm = RoutineEditorViewModel(routine.id, routineRepository, sessionRepository)
        vm.uiState.test {
            val loaded = awaitUntil { !it.loading }
            assertEquals(listOf(ExerciseKind.WEIGHTS, ExerciseKind.CARDIO), loaded.exercises.map { it.kind })
            assertEquals(30 * 60, loaded.exercises[1].durationSec)

            vm.onAddExercise()
            val added = awaitUntil { it.exercises.size == 3 }.exercises[2]
            assertEquals(ExerciseKind.WEIGHTS, added.kind)
            vm.onExerciseNameChange(added.key, "Bike")
            vm.onKindChange(added.key, ExerciseKind.CARDIO)
            vm.onDurationChange(added.key, 20 * 60)
            vm.onDurationStep(added.key, -1)
            vm.onDistanceChange(added.key, 5.0)
            val bike = awaitUntil { it.exercises[2].distance == 5.0 }.exercises[2]
            assertEquals(ExerciseKind.CARDIO, bike.kind)
            assertEquals(1, bike.sets)
            assertEquals(19 * 60, bike.durationSec)
            assertTrue(vm.uiState.value.canSave)
            assertTrue(vm.uiState.value.dirty)

            vm.onSave()
            awaitUntil { it.close }
            cancelAndIgnoreRemainingEvents()
        }
        val saved = routineRepository.getRoutine(routine.id)!!.exercises
        with(saved[2]) {
            assertEquals("Bike", name)
            assertEquals(ExerciseKind.CARDIO, kind)
            assertEquals(1, targetSets)
            assertEquals(19 * 60, targetDurationSec)
            assertEquals(5.0, targetDistance, 0.0)
        }
        assertEquals(routine.exercises, saved.take(2))
    }

    @Test
    fun editorSwitchingToCardioSetsOneSetAndBackKeepsIt() = runTest {
        val routine = mixed()
        val vm = RoutineEditorViewModel(routine.id, routineRepository, sessionRepository)
        vm.uiState.test {
            val bench = awaitUntil { !it.loading }.exercises[0]
            assertEquals(3, bench.sets)
            vm.onKindChange(bench.key, ExerciseKind.CARDIO)
            assertEquals(1, awaitUntil { it.exercises[0].kind == ExerciseKind.CARDIO }.exercises[0].sets)
            vm.onKindChange(bench.key, ExerciseKind.WEIGHTS)
            val back = awaitUntil { it.exercises[0].kind == ExerciseKind.WEIGHTS }.exercises[0]
            assertEquals(1, back.sets)
            assertEquals(8, back.reps)
            assertEquals(135.0, back.weight, 0.0)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
