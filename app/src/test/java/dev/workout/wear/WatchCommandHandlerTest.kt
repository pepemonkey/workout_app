package dev.workout.wear

import dev.workout.domain.model.ExerciseDraft
import dev.workout.domain.model.ExerciseKind
import dev.workout.domain.model.RoutineDraft
import dev.workout.domain.model.SessionStatus
import dev.workout.testing.DatabaseTest
import dev.workout.wear.protocol.WatchCommand
import dev.workout.wear.protocol.WatchNextTarget
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WatchCommandHandlerTest : DatabaseTest() {

    // Built on access: the repositories only exist once the database has been opened.
    private val handler: WatchCommandHandler
        get() = WatchCommandHandler(routineRepository, sessionRepository)

    /** A routine with one cardio and one swim exercise, alongside the seeded weights ones. */
    private suspend fun createCardioAndSwimRoutine() = routineRepository.createRoutine(
        RoutineDraft(
            "Mixed",
            listOf(
                ExerciseDraft(
                    null, "Run", 1, 0, 0.0, ExerciseKind.CARDIO,
                    targetDurationSec = 30 * 60, targetDistance = 3.0, targetIncline = 1.0,
                ),
                ExerciseDraft(
                    null, "400s", 1, 8, 0.0, ExerciseKind.SWIM,
                    targetIntervalSec = 100, targetYards = 100,
                ),
            ),
        ),
    )

    @Test
    fun startStartsSession() = runTest {
        val routines = seed()

        val applied = handler.handle(WatchCommand.Start(routines[0].id))

        assertTrue(applied)
        val inProgress = sessionRepository.observeInProgressSession().first()
        assertEquals(routines[0].id, inProgress?.routineId)
        assertEquals(routines[0].name, inProgress?.routineName)
    }

    @Test
    fun startWhileInProgressReturnsFalse() = runTest {
        val routines = seed()
        val first = handler.handle(WatchCommand.Start(routines[0].id))
        assertTrue(first)

        val applied = handler.handle(WatchCommand.Start(routines[1].id))

        assertFalse(applied)
        // The workout already running is untouched.
        assertEquals(routines[0].id, sessionRepository.observeInProgressSession().first()?.routineId)
    }

    @Test
    fun startUnknownRoutineReturnsFalse() = runTest {
        seed()

        val applied = handler.handle(WatchCommand.Start("nope"))

        assertFalse(applied)
        assertNull(sessionRepository.observeInProgressSession().first())
    }

    @Test
    fun setCompletedFillsFromTarget() = runTest {
        val session = sessionRepository.startSession(push().id)
        val target = session.exercises[0].sets[0]

        val applied = handler.handle(WatchCommand.SetCompleted(target.id, true))

        assertTrue(applied)
        val stored = sessionRepository.getSession(session.id)!!.exercises[0].sets[0]
        assertTrue(stored.completed)
        // Checking an unlogged set takes the target it was snapshotted with.
        assertEquals(target.targetReps, stored.reps)
        assertEquals(target.targetWeight, stored.weight!!, 0.0)
    }

    @Test
    fun updateRepsAndWeight() = runTest {
        val session = sessionRepository.startSession(push().id)
        val set = session.exercises[0].sets[0]

        assertTrue(handler.handle(WatchCommand.UpdateReps(set.id, 12)))
        assertTrue(handler.handle(WatchCommand.UpdateWeight(set.id, 140.0)))

        val stored = sessionRepository.getSession(session.id)!!.exercises[0].sets[0]
        assertEquals(12, stored.reps)
        assertEquals(140.0, stored.weight!!, 0.0)
    }

    @Test
    fun negativeRepsClampToZero() = runTest {
        val session = sessionRepository.startSession(push().id)
        val set = session.exercises[0].sets[0]

        // The repository rejects negative reps; the handler floors them instead of dropping the edit.
        assertTrue(handler.handle(WatchCommand.UpdateReps(set.id, -3)))

        assertEquals(0, sessionRepository.getSession(session.id)!!.exercises[0].sets[0].reps)
    }

    @Test
    fun cardioAndSwimUpdates() = runTest {
        val routine = createCardioAndSwimRoutine()
        val session = sessionRepository.startSession(routine.id)
        val run = session.exercises[0].sets.single()
        val swim = session.exercises[1].sets.single()

        assertTrue(handler.handle(WatchCommand.UpdateDuration(run.id, 25 * 60)))
        assertTrue(handler.handle(WatchCommand.UpdateDistance(run.id, 3.2)))
        assertTrue(handler.handle(WatchCommand.UpdateIncline(run.id, 2.5)))
        assertTrue(handler.handle(WatchCommand.UpdateInterval(swim.id, 95)))
        assertTrue(handler.handle(WatchCommand.UpdateInterval(swim.id, -5)))

        val after = sessionRepository.getSession(session.id)!!
        val runAfter = after.exercises[0].sets.single()
        assertEquals(25 * 60, runAfter.durationSec)
        assertEquals(3.2, runAfter.distance!!, 0.0)
        assertEquals(2.5, runAfter.incline!!, 0.0)
        // Each value lands on the set it names, not on the other kind's entry.
        assertNull(runAfter.intervalSec)

        val swimAfter = after.exercises[1].sets.single()
        assertEquals(0, swimAfter.intervalSec)
        assertNull(swimAfter.durationSec)
        assertNull(swimAfter.distance)
        assertNull(swimAfter.incline)
    }

    @Test
    fun finishWritesTargetsAndKeepsNotes() = runTest {
        val push = push()
        val session = sessionRepository.startSession(push.id)
        sessionRepository.updateNotes(session.id, "felt good")
        val bench = push.exercises[0]

        val applied = handler.handle(
            WatchCommand.Finish(
                session.id,
                listOf(WatchNextTarget(bench.id, sets = 4, reps = 8, weight = 145.0)),
            ),
        )

        assertTrue(applied)
        val finished = sessionRepository.getSession(session.id)!!
        assertEquals(SessionStatus.COMPLETED, finished.status)
        // The notes typed on the phone survive a save from the watch.
        assertEquals("felt good", finished.notes)
        assertNull(sessionRepository.observeInProgressSession().first())
        val stored = routineRepository.getRoutine(push.id)!!.exercises[0]
        assertEquals(4, stored.targetSets)
        assertEquals(8, stored.targetReps)
        assertEquals(145.0, stored.targetWeight, 0.0)
    }

    @Test
    fun finishUnknownOrFinishedSessionReturnsFalse() = runTest {
        val push = push()
        val session = sessionRepository.startSession(push.id)
        val targets = listOf(WatchNextTarget(push.exercises[0].id, sets = 4, reps = 8, weight = 145.0))

        assertFalse(handler.handle(WatchCommand.Finish("nope", emptyList())))

        assertTrue(handler.handle(WatchCommand.Finish(session.id, targets)))
        // A second save (the watch was still on the Finish screen) is ignored, not applied again.
        assertFalse(handler.handle(WatchCommand.Finish(session.id, targets)))
        assertEquals(SessionStatus.COMPLETED, sessionRepository.getSession(session.id)!!.status)
    }

    @Test
    fun discardDiscards() = runTest {
        val push = push()
        val session = sessionRepository.startSession(push.id)

        assertTrue(handler.handle(WatchCommand.Discard(session.id)))

        assertEquals(SessionStatus.DISCARDED, sessionRepository.getSession(session.id)!!.status)
        assertNull(sessionRepository.observeInProgressSession().first())
        // The routine's targets are left alone.
        assertEquals(push, routineRepository.getRoutine(push.id))

        assertFalse(handler.handle(WatchCommand.Discard(session.id)))
        assertFalse(handler.handle(WatchCommand.Discard("nope")))
    }

    @Test
    fun requestStateReturnsTrue() = runTest {
        seed()

        // Nothing to write; the publisher answers with the state it pushes anyway.
        assertTrue(handler.handle(WatchCommand.RequestState))
    }

    @Test
    fun unknownSetIdDoesNotThrow() = runTest {
        seed()

        listOf(
            WatchCommand.SetCompleted("nope", true),
            WatchCommand.UpdateReps("nope", 5),
            WatchCommand.UpdateWeight("nope", 140.0),
            WatchCommand.UpdateDuration("nope", 60),
            WatchCommand.UpdateDistance("nope", 1.0),
            WatchCommand.UpdateIncline("nope", 1.0),
            WatchCommand.UpdateInterval("nope", 60),
        ).forEach { command ->
            assertFalse("Expected $command to be ignored", handler.handle(command))
        }
    }
}
