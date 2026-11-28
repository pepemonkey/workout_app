package dev.workout.ui

import app.cash.turbine.test
import dev.workout.testing.DatabaseTest
import dev.workout.testing.MainDispatcherRule
import dev.workout.testing.awaitUntil
import dev.workout.ui.history.HistoryDetailViewModel
import dev.workout.ui.history.HistoryViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HistoryViewModelTest : DatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun emptyStateWhenNoSessions() = runTest {
        seed()
        // An in-progress and a discarded session don't count.
        val discarded = sessionRepository.startSession(push().id)
        sessionRepository.discardSession(discarded.id)
        sessionRepository.startSession(push().id)

        HistoryViewModel(sessionRepository).uiState.test {
            val state = awaitUntil { !it.loading }
            assertTrue(state.isEmpty)
            assertTrue(state.items.isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun listsCompletedSessionsNewestFirstWithSetCounts() = runTest {
        val (push, legs) = seed()

        val first = sessionRepository.startSession(push.id)
        first.exercises.flatMap { it.sets }.drop(1).forEach { sessionRepository.setSetCompleted(it.id, true) }
        sessionRepository.finishSession(first.id, emptyList(), null)

        clock.advanceMillis(86_400_000)
        val discarded = sessionRepository.startSession(legs.id)
        sessionRepository.discardSession(discarded.id)

        clock.advanceMillis(86_400_000)
        val second = sessionRepository.startSession(legs.id)
        sessionRepository.setSetCompleted(second.exercises[0].sets[0].id, true)
        sessionRepository.finishSession(second.id, emptyList(), null)

        HistoryViewModel(sessionRepository).uiState.test {
            val state = awaitUntil { !it.loading }
            assertFalse(state.isEmpty)
            assertEquals(listOf(second.id, first.id), state.items.map { it.sessionId })
            assertEquals(listOf("Legs", "Push"), state.items.map { it.routineName })
            assertEquals(listOf("1 of 15 sets", "14 of 15 sets"), state.items.map { it.setsLabel })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun datesShowInTheSessionsOwnZone() = runTest {
        // 03:00 UTC on Nov 2 is still Nov 1 in Chicago, where the session happened.
        clock.now = Instant.parse("2026-11-02T03:00:00Z")
        val session = sessionRepository.startSession(push().id)
        sessionRepository.finishSession(session.id, emptyList(), null)

        HistoryViewModel(sessionRepository).uiState.test {
            val item = awaitUntil { it.items.isNotEmpty() }.items.single()
            assertEquals(ZoneId.of("America/Chicago"), item.dateTime.zone)
            assertEquals(LocalDate.of(2026, 11, 1), item.date)
            assertEquals(21, item.dateTime.hour)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun historyUpdatesWhenASessionIsSaved() = runTest {
        val session = sessionRepository.startSession(push().id)
        HistoryViewModel(sessionRepository).uiState.test {
            assertTrue(awaitUntil { !it.loading }.isEmpty)
            sessionRepository.finishSession(session.id, emptyList(), null)
            assertEquals(session.id, awaitUntil { it.items.isNotEmpty() }.items.single().sessionId)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun detailShowsExercisesSetsAndNotes() = runTest {
        val session = sessionRepository.startSession(push().id)
        val bench = session.exercises[0]
        sessionRepository.updateSetReps(bench.sets[0].id, 6)
        sessionRepository.updateSetWeight(bench.sets[0].id, 140.0)
        sessionRepository.setSetCompleted(bench.sets[0].id, true)
        sessionRepository.removeSet(bench.sets[2].id)
        sessionRepository.finishSession(session.id, emptyList(), "Shoulder felt tight")

        HistoryDetailViewModel(session.id, sessionRepository).uiState.test {
            val state = awaitUntil { !it.loading }
            assertFalse(state.notFound)
            assertEquals("Push", state.routineName)
            assertEquals("Shoulder felt tight", state.notes)
            assertEquals(5, state.exercises.size)
            val sets = state.exercises[0].sets
            assertEquals(2, sets.size) // the removed set isn't shown
            assertEquals(6, sets[0].reps)
            assertEquals(140.0, sets[0].weight!!, 0.0)
            assertEquals(135.0, sets[0].targetWeight, 0.0)
            assertEquals(null, sets[1].reps)
            assertTrue(sets[0].completed)
            assertFalse(sets[1].completed)
            assertEquals(1, state.completedSets)
            assertEquals(14, state.totalSets)
            assertEquals(ZoneId.of("America/Chicago"), state.dateTime!!.zone)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun detailIsNotShownForSessionsThatArentCompleted() = runTest {
        val session = sessionRepository.startSession(push().id)
        HistoryDetailViewModel(session.id, sessionRepository).uiState.test {
            assertTrue(awaitUntil { !it.loading }.notFound)
            cancelAndIgnoreRemainingEvents()
        }
        HistoryDetailViewModel("missing", sessionRepository).uiState.test {
            assertTrue(awaitUntil { !it.loading }.notFound)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
