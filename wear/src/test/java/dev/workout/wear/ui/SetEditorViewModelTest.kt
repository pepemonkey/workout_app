package dev.workout.wear.ui

import app.cash.turbine.test
import dev.workout.domain.model.ExerciseKind
import dev.workout.wear.protocol.WatchCommand
import dev.workout.wear.protocol.WatchSet
import dev.workout.wear.testing.FakePhoneLink
import dev.workout.wear.testing.MainDispatcherRule
import dev.workout.wear.testing.awaitUntil
import dev.workout.wear.testing.cardioExercise
import dev.workout.wear.testing.cardioSet
import dev.workout.wear.testing.stateWith
import dev.workout.wear.testing.swimExercise
import dev.workout.wear.testing.swimSet
import dev.workout.wear.testing.weightsExercise
import dev.workout.wear.testing.weightsSet
import dev.workout.wear.ui.seteditor.SetEditorViewModel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SetEditorViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    /** The second set of the default weights exercise. */
    private val setId = "ex1-set2"

    /** A phone showing the default weights exercise, or one holding [sets] instead of its own. */
    private fun weightsLink(vararg sets: WatchSet): FakePhoneLink {
        val exercise = if (sets.isEmpty()) weightsExercise() else weightsExercise(sets = sets.toList())
        return FakePhoneLink(stateWith(exercise))
    }

    @Test
    fun initFromLoggedElseTarget() = runTest {
        val link = weightsLink(weightsSet(setId, setNumber = 2, reps = 8, weight = null, targetReps = 10, targetWeight = 135.0))
        val viewModel = SetEditorViewModel(link, setId)
        viewModel.uiState.test {
            val state = awaitUntil { !it.loading }
            assertFalse(state.missing)
            assertFalse(state.closed)
            assertNull(state.error)
            assertEquals("Bench press", state.exerciseName)
            assertEquals(ExerciseKind.WEIGHTS, state.kind)
            assertEquals(2, state.setNumber)
            assertEquals(8, state.reps)
            assertEquals(135.0, state.weight, 0.0)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun stepRepsSendsAbsolute() = runTest {
        val link = weightsLink(weightsSet(setId, setNumber = 2, reps = 8, weight = 140.0))
        val viewModel = SetEditorViewModel(link, setId)
        viewModel.uiState.test {
            awaitUntil { !it.loading }
            viewModel.stepReps(1)
            viewModel.stepReps(1)
            assertEquals(
                listOf<WatchCommand>(
                    WatchCommand.UpdateReps(setId = setId, reps = 9),
                    WatchCommand.UpdateReps(setId = setId, reps = 10),
                ),
                link.sent,
            )
            assertEquals(10, awaitUntil { it.reps == 10 }.reps)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun repsNeverNegative() = runTest {
        val link = weightsLink(weightsSet(setId, setNumber = 2, reps = 1, weight = 135.0))
        val viewModel = SetEditorViewModel(link, setId)
        viewModel.uiState.test {
            awaitUntil { !it.loading }
            viewModel.stepReps(-3)
            viewModel.stepReps(-1)
            assertEquals(0, awaitUntil { it.reps == 0 }.reps)
            assertEquals(
                listOf<WatchCommand>(
                    WatchCommand.UpdateReps(setId = setId, reps = 0),
                    WatchCommand.UpdateReps(setId = setId, reps = 0),
                ),
                link.sent,
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun stepWeightUsesFivePoundSteps() = runTest {
        val link = weightsLink(weightsSet(setId, setNumber = 2, reps = 10, weight = null, targetWeight = 135.0))
        val viewModel = SetEditorViewModel(link, setId)
        viewModel.uiState.test {
            awaitUntil { !it.loading }
            viewModel.stepWeight(1)
            assertEquals(140.0, awaitUntil { it.weight == 140.0 }.weight, 0.0)

            viewModel.stepWeight(-3)
            assertEquals(125.0, awaitUntil { it.weight == 125.0 }.weight, 0.0)
            assertEquals(
                listOf<WatchCommand>(
                    WatchCommand.UpdateWeight(setId = setId, weight = 140.0),
                    WatchCommand.UpdateWeight(setId = setId, weight = 125.0),
                ),
                link.sent,
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun cardioSteps() = runTest {
        val set = cardioSet(setId, targetDurationSec = 1800, targetDistance = 3.0, targetIncline = 0.0)
        val link = FakePhoneLink(stateWith(cardioExercise(id = "ex2", sets = listOf(set))))
        val viewModel = SetEditorViewModel(link, setId)
        viewModel.uiState.test {
            val initial = awaitUntil { !it.loading }
            assertEquals(ExerciseKind.CARDIO, initial.kind)
            assertEquals("Treadmill", initial.exerciseName)
            assertEquals(1800, initial.durationSec)
            assertEquals(3.0, initial.distance, 0.0)
            assertEquals(0.0, initial.incline, 0.0)

            viewModel.stepDuration(1)
            viewModel.stepDistance(1)
            viewModel.stepIncline(-1)

            val state = awaitUntil { it.durationSec == 1860 && it.distance == 3.1 }
            assertEquals(1860, state.durationSec)
            assertEquals(3.1, state.distance, 0.0)
            assertEquals("An incline of 0 stays 0", 0.0, state.incline, 0.0)
            assertEquals(
                listOf<WatchCommand>(
                    WatchCommand.UpdateDuration(setId = setId, durationSec = 1860),
                    WatchCommand.UpdateDistance(setId = setId, distance = 3.1),
                    WatchCommand.UpdateIncline(setId = setId, incline = 0.0),
                ),
                link.sent,
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun swimIntervalStep() = runTest {
        val set = swimSet(setId, targetReps = 10, targetYards = 100, targetIntervalSec = 100)
        val link = FakePhoneLink(stateWith(swimExercise(id = "ex3", sets = listOf(set))))
        val viewModel = SetEditorViewModel(link, setId)
        viewModel.uiState.test {
            val initial = awaitUntil { !it.loading }
            assertEquals(ExerciseKind.SWIM, initial.kind)
            assertEquals(100, initial.intervalSec)
            assertEquals(10, initial.reps)

            viewModel.stepInterval(1)
            viewModel.stepReps(1)
            val state = awaitUntil { it.intervalSec == 105 && it.reps == 11 }
            assertEquals(105, state.intervalSec)
            assertEquals(11, state.reps)
            assertEquals(
                listOf<WatchCommand>(
                    WatchCommand.UpdateInterval(setId = setId, intervalSec = 105),
                    WatchCommand.UpdateReps(setId = setId, reps = 11),
                ),
                link.sent,
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun laterStateDoesNotOverwriteLocalValues() = runTest {
        val link = weightsLink(weightsSet(setId, setNumber = 2, reps = 8, weight = 140.0))
        val viewModel = SetEditorViewModel(link, setId)
        viewModel.uiState.test {
            awaitUntil { !it.loading }
            viewModel.stepReps(1)
            assertEquals(9, viewModel.uiState.value.reps)

            // The phone logs a different set in the meantime; the editor keeps what the watch shows.
            link.mutableState.value =
                stateWith(weightsExercise(sets = listOf(weightsSet(setId, setNumber = 2, reps = 20, weight = 185.0))))
            val state = viewModel.uiState.value
            assertEquals(9, state.reps)
            assertEquals(140.0, state.weight, 0.0)
            assertEquals(listOf<WatchCommand>(WatchCommand.UpdateReps(setId = setId, reps = 9)), link.sent)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun doneSendsCompletedAndCloses() = runTest {
        val link = weightsLink()
        val viewModel = SetEditorViewModel(link, setId)
        viewModel.uiState.test {
            awaitUntil { !it.loading }
            viewModel.done()
            assertTrue(awaitUntil { it.closed }.closed)
            assertEquals(listOf<WatchCommand>(WatchCommand.SetCompleted(setId = setId, completed = true)), link.sent)
            assertNull(viewModel.uiState.value.error)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun missingSet() = runTest {
        val link = FakePhoneLink()
        val viewModel = SetEditorViewModel(link, "gone-set")
        viewModel.uiState.test {
            assertTrue(awaitItem().loading)

            link.mutableState.value = stateWith(weightsExercise())
            val state = awaitUntil { !it.loading }
            assertTrue(state.missing)
            assertEquals("", state.exerciseName)
            assertEquals(0, state.setNumber)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun unreachableSetsError() = runTest {
        val link = weightsLink()
        val viewModel = SetEditorViewModel(link, setId)
        viewModel.uiState.test {
            awaitUntil { !it.loading }
            link.reachable = false
            viewModel.stepWeight(1)
            val failed = awaitUntil { it.error != null }
            assertEquals(PHONE_UNREACHABLE, failed.error)
            assertEquals("The number stays where the user left it", 140.0, failed.weight, 0.0)
            assertTrue(link.sent.isEmpty())

            viewModel.done()
            assertFalse(viewModel.uiState.value.closed)

            link.reachable = true
            viewModel.stepWeight(1)
            val cleared = awaitUntil { it.error == null }
            assertNull(cleared.error)
            assertEquals(145.0, cleared.weight, 0.0)
            assertEquals(listOf<WatchCommand>(WatchCommand.UpdateWeight(setId = setId, weight = 145.0)), link.sent)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
