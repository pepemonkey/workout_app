package dev.workout.wear

import dev.workout.domain.model.NextTarget
import dev.workout.testing.DatabaseTest
import dev.workout.wear.protocol.WatchRoutine
import dev.workout.wear.protocol.WatchState
import dev.workout.wear.protocol.WearJson
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WatchStatePublisherTest : DatabaseTest() {

    /** Decodes what the publisher sent, the way the watch would. Written from Room's threads. */
    private val published = CopyOnWriteArrayList<WatchState>()

    private val recordingSink = object : WatchStateSink {
        override suspend fun publish(bytes: ByteArray) {
            WearJson.decodeState(bytes)?.let { published += it }
        }
    }

    // Built on access: the repositories only exist once the database has been opened.
    private fun publisher(sink: WatchStateSink = recordingSink): WatchStatePublisher =
        WatchStatePublisher(routineRepository, sessionRepository, sink)

    @Test
    fun publishesInitialState() = runTest {
        val routines = seed()

        publisher().start(backgroundScope)

        awaitState("the seeded routines") { it.routines.isNotEmpty() }
        val first = published.first()
        assertEquals(
            routines.map { WatchRoutine(it.id, it.name, it.exercises.size) },
            first.routines,
        )
        assertNull(first.session)
    }

    @Test
    fun publishesWhenSessionStartsAndChanges() = runTest {
        val push = push()
        publisher().start(backgroundScope)
        awaitState("the initial state") { it.session == null }

        val session = sessionRepository.startSession(push.id)
        val started = awaitState("the started session") { it.session?.id == session.id }
        assertEquals(
            push.exercises.map { it.name to it.targetSets },
            started.session!!.exercises.map { it.name to it.sets.size },
        )
        assertTrue(started.session!!.exercises.flatMap { it.sets }.none { it.completed })

        val logged = session.exercises[0].sets[0]
        sessionRepository.setSetCompleted(logged.id, true)
        val checked = awaitState("the checked set") { state ->
            state.session?.exercises?.firstOrNull()?.sets?.firstOrNull()?.completed == true
        }
        val set = checked.session!!.exercises[0].sets[0]
        assertEquals(logged.id, set.id)
        // Checking an empty set fills it from its target, same as on the phone.
        assertEquals(logged.targetReps, set.reps)
        assertEquals(logged.targetWeight, set.weight!!, 0.0)
    }

    @Test
    fun publishesNullSessionAfterFinish() = runTest {
        val push = push()
        publisher().start(backgroundScope)
        val session = sessionRepository.startSession(push.id)
        awaitState("the started session") { it.session?.id == session.id }

        sessionRepository.finishSession(
            session.id,
            listOf(NextTarget(exerciseId = push.exercises[0].id, sets = 4, reps = 8, weight = 145.0)),
            notes = null,
        )

        val last = awaitState("the session to clear") { it.session == null }
        assertNull(last.session)
        assertEquals(push.exercises.size, last.routines.first { it.id == push.id }.exerciseCount)
    }

    @Test
    fun sinkFailureDoesNotStopPublishing() = runTest {
        val push = push()
        val failures = AtomicInteger()
        val flakySink = object : WatchStateSink {
            override suspend fun publish(bytes: ByteArray) {
                // The watch is out of range: the first push fails, later ones work.
                if (failures.getAndIncrement() == 0) throw IOException("Watch not reachable")
                WearJson.decodeState(bytes)?.let { published += it }
            }
        }

        publisher(flakySink).start(backgroundScope)
        awaitValue("the first publish to fail") { failures.get().takeIf { it > 0 } }
        assertEquals(0, published.size)

        val session = sessionRepository.startSession(push.id)
        val state = awaitState("the state after the failure") { it.session?.id == session.id }
        assertEquals(push.id, state.session!!.routineId)
    }

    @Test
    fun doesNotRepublishUnchangedState() = runTest {
        val push = push()
        val session = sessionRepository.startSession(push.id)

        publisher().start(backgroundScope)
        val initial = awaitState("the initial state") { it.session?.id == session.id }

        // Notes are stored on the session but aren't part of WatchState, so the row changes and the
        // snapshot the watch holds does not.
        sessionRepository.updateNotes(session.id, "felt good")
        settle()
        assertEquals("felt good", sessionRepository.getSession(session.id)?.notes)

        assertEquals(1, published.size)
        assertEquals(initial, published.single())
        published.zipWithNext().forEach { (before, after) ->
            assertNotEquals("Re-published a state that had not changed", before, after)
        }
        assertTrue(published.first().session!!.exercises.isNotEmpty())
    }

    /**
     * Polls [read] until it yields something. Room drives its flows from its own threads, so the wait
     * runs on [Dispatchers.Default]'s real clock rather than the virtual one [runTest] controls.
     */
    private suspend fun <T> awaitValue(what: String, read: () -> T?): T =
        withContext(Dispatchers.Default) {
            val deadline = System.nanoTime() + AWAIT_TIMEOUT_NANOS
            while (System.nanoTime() < deadline) {
                read()?.let { return@withContext it }
                delay(POLL_INTERVAL_MS)
            }
            throw IllegalStateException("Timed out waiting for $what. Published: $published")
        }

    /** The latest published state matching [predicate], once one shows up. */
    private suspend fun awaitState(what: String, predicate: (WatchState) -> Boolean): WatchState =
        awaitValue(what) { published.lastOrNull(predicate) }

    /** Gives a duplicate emission the chance to land, so its absence says something. */
    private suspend fun settle(): Unit = withContext(Dispatchers.Default) { delay(SETTLE_MS) }

    private companion object {
        const val AWAIT_TIMEOUT_NANOS = 5_000_000_000L
        const val POLL_INTERVAL_MS = 10L
        const val SETTLE_MS = 300L
    }
}
