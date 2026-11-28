package dev.workout.data

import app.cash.turbine.test
import dev.workout.testing.DatabaseTest
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HistoryQueryTest : DatabaseTest() {

    @Test
    fun historyIsNewestFirstAndOnlyCompleted() = runTest {
        val (push, legs) = seed()

        val older = sessionRepository.startSession(push.id)
        clock.advanceMillis(3_600_000)
        sessionRepository.finishSession(older.id, emptyList(), null)

        clock.advanceMillis(86_400_000)
        val discarded = sessionRepository.startSession(legs.id)
        sessionRepository.discardSession(discarded.id)

        clock.advanceMillis(86_400_000)
        val newer = sessionRepository.startSession(legs.id)
        clock.advanceMillis(3_600_000)
        sessionRepository.finishSession(newer.id, emptyList(), null)

        clock.advanceMillis(86_400_000)
        val inProgress = sessionRepository.startSession(push.id)

        val history = sessionRepository.observeCompletedSessions().first()
        assertEquals(listOf(newer.id, older.id), history.map { it.id })
        assertEquals(listOf("Legs", "Push"), history.map { it.routineName })
        assertTrue(history.none { it.id == discarded.id || it.id == inProgress.id })
        assertEquals(ZoneId.of("America/Chicago"), history[0].zoneId)
    }

    @Test
    fun summaryCountsCompletedAndTotalSets() = runTest {
        val session = sessionRepository.startSession(push().id)
        session.exercises.flatMap { it.sets }.drop(1).forEach {
            sessionRepository.setSetCompleted(it.id, true)
        }
        sessionRepository.finishSession(session.id, emptyList(), null)

        val summary = sessionRepository.observeCompletedSessions().first().single()
        assertEquals(14, summary.completedSets)
        assertEquals(15, summary.totalSets)
    }

    @Test
    fun historyUpdatesWhenSessionIsFinished() = runTest {
        val session = sessionRepository.startSession(push().id)
        sessionRepository.observeCompletedSessions().test {
            assertTrue(awaitItem().isEmpty())
            sessionRepository.finishSession(session.id, emptyList(), null)
            assertEquals(listOf(session.id), awaitItem().map { it.id })
            cancelAndIgnoreRemainingEvents()
        }
    }
}
