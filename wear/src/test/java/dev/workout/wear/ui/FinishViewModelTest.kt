package dev.workout.wear.ui

import app.cash.turbine.test
import dev.workout.domain.model.ExerciseKind
import dev.workout.wear.protocol.WatchCommand
import dev.workout.wear.protocol.WatchNextTarget
import dev.workout.wear.protocol.WatchSessionExercise
import dev.workout.wear.testing.FakePhoneLink
import dev.workout.wear.testing.MainDispatcherRule
import dev.workout.wear.testing.awaitUntil
import dev.workout.wear.testing.cardioExercise
import dev.workout.wear.testing.stateWith
import dev.workout.wear.testing.swimExercise
import dev.workout.wear.testing.withNext
import dev.workout.wear.testing.weightsExercise
import dev.workout.wear.testing.weightsSet
import dev.workout.wear.ui.finish.FinishUiState
import dev.workout.wear.ui.finish.FinishViewModel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class FinishViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    /** The default weights exercise with two sets, so a `sets` of 3 can only come from the target. */
    private fun twoSetWeights(id: String = "ex1"): WatchSessionExercise = weightsExercise(
        id = id,
        sets = listOf(weightsSet("$id-set1"), weightsSet("$id-set2", setNumber = 2)),
    )

    private fun item(state: FinishUiState, exerciseId: String) =
        state.items.single { it.exerciseId == exerciseId }

    @Test
    fun itemsPrefilledFromNext() = runTest {
        val link = FakePhoneLink(stateWith(twoSetWeights().withNext(sets = 3, reps = 8, weight = 140.0)))
        val viewModel = FinishViewModel(link)
        viewModel.uiState.test {
            val state = awaitUntil { !it.loading }
            assertEquals("session1", state.sessionId)
            assertEquals("Push", state.routineName)
            assertFalse(state.saving)
            assertFalse(state.confirmDiscard)
            assertNull(state.error)

            val weights = item(state, "ex1-routine")
            assertEquals("Bench press", weights.name)
            assertEquals(ExerciseKind.WEIGHTS, weights.kind)
            assertEquals(3, weights.sets)
            assertEquals(8, weights.reps)
            assertEquals(140.0, weights.weight, 0.0)
            assertEquals(0, weights.durationSec)
            assertEquals(0.0, weights.distance, 0.0)
            assertEquals(0.0, weights.incline, 0.0)
            assertEquals(0, weights.intervalSec)
            assertEquals(0, weights.yards)
            assertTrue("Just looking at the screen never writes to the phone", link.sent.isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun exercisesWithoutNextAreLeftOut() = runTest {
        val weights = twoSetWeights().withNext(sets = 3, reps = 8, weight = 140.0)
        // No next target: the exercise is no longer in the routine, so there is nothing to update.
        val cardio = cardioExercise(id = "ex2")
        val swim = swimExercise(id = "ex3").withNext(sets = 2, reps = 10, weight = 0.0, intervalSec = 100, yards = 100)
        val viewModel = FinishViewModel(FakePhoneLink(stateWith(weights, cardio, swim)))
        viewModel.uiState.test {
            val state = awaitUntil { !it.loading }
            assertEquals(listOf("ex1-routine", "ex3-routine"), state.items.map { it.exerciseId })

            val swimItem = item(state, "ex3-routine")
            assertEquals("Freestyle", swimItem.name)
            assertEquals(ExerciseKind.SWIM, swimItem.kind)
            assertEquals(2, swimItem.sets)
            assertEquals(10, swimItem.reps)
            assertEquals(100, swimItem.intervalSec)
            assertEquals(100, swimItem.yards)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun laterStateDoesNotOverwriteEdits() = runTest {
        val link = FakePhoneLink(stateWith(twoSetWeights().withNext(sets = 3, reps = 8, weight = 140.0)))
        val viewModel = FinishViewModel(link)
        viewModel.uiState.test {
            awaitUntil { !it.loading }
            viewModel.stepReps("ex1-routine", 1)
            assertEquals(9, item(viewModel.uiState.value, "ex1-routine").reps)

            // The phone publishes again with a different suggestion; the watch keeps what was edited.
            link.mutableState.value = stateWith(twoSetWeights().withNext(sets = 5, reps = 12, weight = 185.0))
            val weights = item(viewModel.uiState.value, "ex1-routine")
            assertEquals(9, weights.reps)
            assertEquals(3, weights.sets)
            assertEquals(140.0, weights.weight, 0.0)
            assertTrue(link.sent.isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun stepsClamp() = runTest {
        val weights = twoSetWeights().withNext(sets = 1, reps = 0, weight = 140.0)
        val cardio = cardioExercise(id = "ex2").withNext(sets = 1, reps = 0, weight = 0.0, durationSec = 60)
        val swim = swimExercise(id = "ex3").withNext(sets = 1, reps = 0, weight = 0.0, intervalSec = 5)
        val link = FakePhoneLink(stateWith(weights, cardio, swim))
        val viewModel = FinishViewModel(link)
        viewModel.uiState.test {
            awaitUntil { !it.loading }

            viewModel.stepSets("ex1-routine", -3)
            viewModel.stepReps("ex1-routine", -5)
            viewModel.stepDuration("ex2-routine", -2)
            viewModel.stepInterval("ex3-routine", -3)
            val clamped = awaitUntil { state ->
                item(state, "ex1-routine").sets == 1 && item(state, "ex1-routine").reps == 0 &&
                    item(state, "ex2-routine").durationSec == 0 && item(state, "ex3-routine").intervalSec == 0
            }
            assertEquals(1, item(clamped, "ex1-routine").sets)
            assertEquals(0, item(clamped, "ex1-routine").reps)
            assertEquals(0, item(clamped, "ex2-routine").durationSec)
            assertEquals(0, item(clamped, "ex3-routine").intervalSec)

            viewModel.stepWeight("ex1-routine", 1)
            val heavier = awaitUntil { item(it, "ex1-routine").weight == 145.0 }
            assertEquals("A weight step is 5 lb", 145.0, item(heavier, "ex1-routine").weight, 0.0)
            assertTrue("Steps are local until Save", link.sent.isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun cardioAndSwimSteps() = runTest {
        val cardio = cardioExercise(id = "ex2")
            .withNext(sets = 1, reps = 0, weight = 0.0, durationSec = 1800, distance = 3.0, incline = 2.0)
        val swim = swimExercise(id = "ex3").withNext(sets = 1, reps = 10, weight = 0.0, intervalSec = 100, yards = 100)
        val viewModel = FinishViewModel(FakePhoneLink(stateWith(cardio, swim)))
        viewModel.uiState.test {
            awaitUntil { !it.loading }

            viewModel.stepDistance("ex2-routine", 1)
            viewModel.stepIncline("ex2-routine", 1)
            viewModel.stepDuration("ex2-routine", 1)
            viewModel.stepYards("ex3-routine", 1)
            viewModel.stepReps("ex3-routine", 1)

            val state = awaitUntil { settled ->
                val c = item(settled, "ex2-routine")
                val s = item(settled, "ex3-routine")
                c.distance == 3.1 && c.incline == 2.5 && c.durationSec == 1860 && s.yards == 125 && s.reps == 11
            }
            val cardioItem = item(state, "ex2-routine")
            assertEquals(3.1, cardioItem.distance, 0.0)
            assertEquals(2.5, cardioItem.incline, 0.0)
            assertEquals(1860, cardioItem.durationSec)
            val swimItem = item(state, "ex3-routine")
            assertEquals(125, swimItem.yards)
            assertEquals("A swim count is stepped with reps", 11, swimItem.reps)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun saveSendsFinishWithEditedTargets() = runTest {
        val weights = twoSetWeights().withNext(sets = 3, reps = 8, weight = 140.0)
        val swim = swimExercise(id = "ex3").withNext(sets = 2, reps = 10, weight = 0.0, intervalSec = 100, yards = 100)
        val link = FakePhoneLink(stateWith(weights, swim))
        val viewModel = FinishViewModel(link)
        viewModel.uiState.test {
            awaitUntil { !it.loading }
            viewModel.stepReps("ex1-routine", 1)
            viewModel.stepWeight("ex1-routine", -1)
            viewModel.stepYards("ex3-routine", 2)

            viewModel.save()
            assertEquals(
                listOf<WatchCommand>(
                    WatchCommand.Finish(
                        sessionId = "session1",
                        targets = listOf(
                            WatchNextTarget(exerciseId = "ex1-routine", sets = 3, reps = 9, weight = 135.0),
                            WatchNextTarget(
                                exerciseId = "ex3-routine",
                                sets = 2,
                                reps = 10,
                                weight = 0.0,
                                intervalSec = 100,
                                yards = 150,
                            ),
                        ),
                    ),
                ),
                link.sent,
            )
            val state = awaitUntil { it.saving }
            assertTrue(state.saving)
            assertNull(state.error)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun saveTwiceSendsOnce() = runTest {
        val link = FakePhoneLink(stateWith(twoSetWeights().withNext(sets = 3, reps = 8, weight = 140.0)))
        val viewModel = FinishViewModel(link)
        viewModel.uiState.test {
            awaitUntil { !it.loading }
            viewModel.save()
            viewModel.save()
            assertTrue(awaitUntil { it.saving }.saving)
            assertEquals(1, link.sent.size)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun saveUnreachable() = runTest {
        val link = FakePhoneLink(stateWith(twoSetWeights().withNext(sets = 3, reps = 8, weight = 140.0)))
        val viewModel = FinishViewModel(link)
        link.reachable = false
        viewModel.uiState.test {
            awaitUntil { !it.loading }
            viewModel.save()
            val failed = awaitUntil { it.error != null }
            assertEquals(PHONE_UNREACHABLE, failed.error)
            assertFalse("Save unlocks so the user can try again", failed.saving)
            assertTrue(link.sent.isEmpty())

            link.reachable = true
            viewModel.save()
            val saved = awaitUntil { it.saving }
            assertNull(saved.error)
            val targets = listOf(
                WatchNextTarget(exerciseId = "ex1-routine", sets = 3, reps = 8, weight = 140.0),
            )
            assertEquals(listOf<WatchCommand>(WatchCommand.Finish(sessionId = "session1", targets = targets)), link.sent)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun discardNeedsTwoTaps() = runTest {
        val link = FakePhoneLink(stateWith(twoSetWeights().withNext(sets = 3, reps = 8, weight = 140.0)))
        val viewModel = FinishViewModel(link)
        viewModel.uiState.test {
            awaitUntil { !it.loading }
            viewModel.discard()
            assertTrue("The first tap only asks", awaitUntil { it.confirmDiscard }.confirmDiscard)
            assertTrue(link.sent.isEmpty())

            viewModel.discard()
            assertEquals(listOf<WatchCommand>(WatchCommand.Discard(sessionId = "session1")), link.sent)
            val state = viewModel.uiState.value
            assertFalse(state.confirmDiscard)
            assertFalse(state.saving)
            assertNull(state.error)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun stepResetsDiscardConfirm() = runTest {
        val link = FakePhoneLink(stateWith(twoSetWeights().withNext(sets = 3, reps = 8, weight = 140.0)))
        val viewModel = FinishViewModel(link)
        viewModel.uiState.test {
            awaitUntil { !it.loading }
            viewModel.discard()
            assertTrue(awaitUntil { it.confirmDiscard }.confirmDiscard)

            viewModel.stepReps("ex1-routine", 1)
            val reset = awaitUntil { !it.confirmDiscard }
            assertFalse(reset.confirmDiscard)
            assertEquals(9, item(reset, "ex1-routine").reps)
            assertTrue(link.sent.isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun noSessionStopsLoading() = runTest {
        val link = FakePhoneLink(stateWith())
        val viewModel = FinishViewModel(link)
        viewModel.uiState.test {
            val state = awaitUntil { !it.loading }
            assertFalse(state.loading)
            assertNull(state.sessionId)
            assertTrue(state.items.isEmpty())
            assertFalse(state.saving)
            assertFalse(state.confirmDiscard)

            // Nothing to finish or discard, so neither tap reaches the phone.
            viewModel.save()
            viewModel.discard()
            assertTrue(link.sent.isEmpty())
            assertFalse(viewModel.uiState.value.confirmDiscard)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
