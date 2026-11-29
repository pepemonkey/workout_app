package dev.workout.ui

import app.cash.turbine.test
import dev.workout.domain.model.Cardio
import dev.workout.domain.model.ExerciseDraft
import dev.workout.domain.model.ExerciseKind
import dev.workout.domain.model.LoggedField
import dev.workout.domain.model.Routine
import dev.workout.domain.model.RoutineDraft
import dev.workout.domain.model.SessionExercise
import dev.workout.domain.model.SessionSet
import dev.workout.testing.DatabaseTest
import dev.workout.testing.MainDispatcherRule
import dev.workout.testing.awaitUntil
import dev.workout.testing.rawRow
import dev.workout.ui.editor.RoutineEditorViewModel
import dev.workout.ui.finish.FinishViewModel
import dev.workout.ui.session.SessionViewModel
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
class InclineAndSharedTargetTest : DatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private suspend fun walk(): Routine = routineRepository.createRoutine(
        RoutineDraft(
            "Walk",
            listOf(ExerciseDraft(null, "Incline walk", 1, 0, 0.0, ExerciseKind.CARDIO, 30 * 60, 2.0, 12.3)),
        ),
    )

    // Incline: domain

    @Test
    fun inclineRoundsToHalfPercentAndFormats() {
        assertEquals(12.5, Cardio.normalizeIncline(12.3), 0.0)
        assertEquals(12.0, Cardio.normalizeIncline(12.2), 0.0)
        assertEquals(0.0, Cardio.normalizeIncline(-3.0), 0.0)
        assertEquals(0.0, Cardio.normalizeIncline(Double.NaN), 0.0)
        assertEquals("12", Cardio.formatIncline(12.0))
        assertEquals("2.5% incline", Cardio.formatInclineWithUnit(2.5))
    }

    @Test
    fun negativeInclineIsInvalid() {
        val draft = RoutineDraft(
            "Walk",
            listOf(ExerciseDraft(null, "Walk", 1, 0, 0.0, ExerciseKind.CARDIO, 60, 1.0, -1.0)),
        )
        assertTrue(draft.problems().contains("Incline can't be negative."))
    }

    // Incline: repository

    @Test
    fun inclineTargetIsStoredSnapshottedAndFilledOnCheck() = runTest {
        val routine = walk()
        val exercise = routine.exercises.single()
        assertEquals(12.5, exercise.targetIncline, 0.0)

        val session = sessionRepository.startSession(routine.id)
        val entry = session.exercises.single().sets.single()
        assertEquals(12.5, entry.targetIncline, 0.0)
        assertNull(entry.incline)

        sessionRepository.setSetCompleted(entry.id, true)
        assertEquals(12.5, sessionRepository.getSession(session.id)!!.exercises.single().sets.single().incline!!, 0.0)
    }

    @Test
    fun loggingAndClearingInclineTouchesOnlyThatField() = runTest {
        val session = sessionRepository.startSession(walk().id)
        val entry = session.exercises.single().sets.single()
        clock.advanceMillis(1_000)
        sessionRepository.updateSetIncline(entry.id, 9.8)
        val logged = sessionRepository.getSession(session.id)!!.exercises.single().sets.single()
        assertEquals(10.0, logged.incline!!, 0.0)
        assertNull(logged.durationSec)
        assertEquals(clock.millis(), db.rawRow("session_set", entry.id).updatedAt)

        sessionRepository.clearSetValue(entry.id, LoggedField.INCLINE)
        assertNull(sessionRepository.getSession(session.id)!!.exercises.single().sets.single().incline)
    }

    // Incline: ViewModels

    @Test
    fun sessionInclineStepperStartsFromTheTarget() = runTest {
        val session = sessionRepository.startSession(walk().id)
        val entry = session.exercises.single().sets.single()
        val vm = SessionViewModel(session.id, sessionRepository, backgroundScope)
        vm.uiState.test {
            awaitUntil { !it.loading }
            vm.onInclineStep(entry.id, 1)
            awaitUntil { it.exercises.single().sets.single().incline == 13.0 }
            vm.onInclineChange(entry.id, 4.0)
            awaitUntil { it.exercises.single().sets.single().incline == 4.0 }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun finishSavesAChangedInclineTarget() = runTest {
        val routine = walk()
        val walkId = routine.exercises.single().id
        val session = sessionRepository.startSession(routine.id)
        val vm = FinishViewModel(session.id, sessionRepository, routineRepository, backgroundScope)
        vm.uiState.test {
            assertEquals(12.5, awaitUntil { !it.loading }.items.single().incline, 0.0)
            vm.onInclineStep(walkId, -1)
            awaitUntil { it.items.single().incline == 12.0 }
            vm.onSave()
            awaitUntil { it.saved }
            cancelAndIgnoreRemainingEvents()
        }
        val saved = routineRepository.getRoutine(routine.id)!!.exercises.single()
        assertEquals(12.0, saved.targetIncline, 0.0)
        assertEquals(30 * 60, saved.targetDurationSec)
    }

    @Test
    fun editorEditsAndSavesIncline() = runTest {
        val routine = walk()
        val vm = RoutineEditorViewModel(routine.id, routineRepository, sessionRepository)
        vm.uiState.test {
            val row = awaitUntil { !it.loading }.exercises.single()
            assertEquals(12.5, row.incline, 0.0)
            vm.onInclineStep(row.key, 2)
            vm.onInclineChange(row.key, 3.7) // rounds to 3.5
            awaitUntil { it.exercises.single().incline == 3.5 }
            vm.onSave()
            awaitUntil { it.close }
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(3.5, routineRepository.getRoutine(routine.id)!!.exercises.single().targetIncline, 0.0)
    }

    // Text

    private val set = SessionSet(
        id = "s", sessionExerciseId = "se", setNumber = 1, reps = null, weight = null,
        targetReps = 15, targetWeight = 135.0, completed = false,
    )

    private fun exercise(kind: ExerciseKind, vararg sets: SessionSet) =
        SessionExercise("se", "session", "e", "Squat", 0, sets.toList(), kind)

    @Test
    fun cardioTextIncludesInclineOnlyWhenThere() {
        val cardio = set.copy(targetReps = 0, targetWeight = 0.0, targetDurationSec = 1800, targetDistance = 2.0)
        assertEquals("30:00 · 2 mi", SetText.target(cardio, ExerciseKind.CARDIO))
        val inclined = cardio.copy(targetIncline = 12.0)
        assertEquals("30:00 · 2 mi · 12% incline", SetText.target(inclined, ExerciseKind.CARDIO))
        assertEquals("30:00 · 12% incline", SetText.target(inclined.copy(targetDistance = 0.0), ExerciseKind.CARDIO))
        assertEquals(
            "28:00 · 2 mi · 10% incline",
            SetText.did(inclined.copy(durationSec = 1680, distance = 2.0, incline = 10.0), ExerciseKind.CARDIO),
        )
        assertEquals("— · — mi · 10% incline", SetText.did(inclined.copy(incline = 10.0), ExerciseKind.CARDIO))
    }

    @Test
    fun sharedTargetIsShownOnceWhenEverySetMatches() {
        val same = exercise(ExerciseKind.WEIGHTS, set, set.copy(id = "2", setNumber = 2), set.copy(id = "3", setNumber = 3))
        assertEquals("Target: 15 × 135 lb", SetText.sharedTargetLabel(same))

        val differs = exercise(ExerciseKind.WEIGHTS, set, set.copy(id = "2", setNumber = 2, targetReps = 12))
        assertNull(SetText.sharedTargetLabel(differs))
        assertNull(SetText.sharedTargetLabel(exercise(ExerciseKind.WEIGHTS)))

        val cardio = set.copy(targetReps = 0, targetWeight = 0.0, targetDurationSec = 1800)
        assertEquals("Target: 30:00", SetText.sharedTargetLabel(exercise(ExerciseKind.CARDIO, cardio)))
    }

    @Test
    fun sessionStartsWithASharedTargetUntilASetDiffers() = runTest {
        val session = sessionRepository.startSession(push().id)
        val bench = session.exercises[0]
        assertEquals("Target: 8 × 135 lb", SetText.sharedTargetLabel(bench))
        // Added sets copy the last set's target, so the target stays shared.
        sessionRepository.addSet(bench.id)
        val withAdded = sessionRepository.getSession(session.id)!!.exercises[0]
        assertEquals(4, withAdded.sets.size)
        assertEquals("Target: 8 × 135 lb", SetText.sharedTargetLabel(withAdded))
        // A set with a different target (e.g. from before a migration) brings back per-row targets.
        val mixed = withAdded.copy(sets = withAdded.sets + withAdded.sets[0].copy(id = "x", targetReps = 6))
        assertFalse(SetText.sharedTargetLabel(mixed) != null)
    }
}
