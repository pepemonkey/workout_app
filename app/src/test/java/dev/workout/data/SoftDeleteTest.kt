package dev.workout.data

import dev.workout.domain.model.NextTarget
import dev.workout.testing.DatabaseTest
import dev.workout.testing.rawRows
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Soft-deleted rows must not appear in any normal query. */
@RunWith(RobolectricTestRunner::class)
class SoftDeleteTest : DatabaseTest() {

    @Test
    fun removedSetsAreHiddenEverywhere() = runTest {
        val push = push()
        val session = sessionRepository.startSession(push.id)
        val bench = session.exercises[0]
        sessionRepository.setSetCompleted(bench.sets[0].id, true)
        sessionRepository.removeSet(bench.sets[0].id)

        val dao = db.sessionDao()
        assertNull(dao.getSet(bench.sets[0].id))
        assertEquals(2, dao.getSetsForSessionExercise(bench.id).size)
        assertEquals(14, dao.getSetsForSession(session.id).size)
        assertEquals(14, dao.observeSetsForSession(session.id).first().size)
        assertEquals(2, sessionRepository.getSession(session.id)!!.exercises[0].sets.size)
        assertEquals(2, sessionRepository.observeSession(session.id).first()!!.exercises[0].sets.size)
        assertEquals(2, sessionRepository.observeInProgressSession().first()!!.exercises[0].sets.size)
        // Editing a removed set is rejected.
        assertTrue(runCatching { sessionRepository.updateSetReps(bench.sets[0].id, 1) }.isFailure)

        sessionRepository.finishSession(session.id, emptyList(), null)
        val summary = sessionRepository.observeCompletedSessions().first().single()
        assertEquals(14, summary.totalSets)
        assertEquals(0, summary.completedSets) // the checked set was removed
        // The row is still stored.
        assertEquals(15, db.rawRows("session_set").size)
    }

    @Test
    fun softDeletedRoutinesAndExercisesAreHidden() = runTest {
        val routines = seed()
        val dao = db.routineDao()
        val legs = routines[1]
        dao.updateRoutine(dao.getRoutine(legs.id)!!.copy(deletedAt = 5L, updatedAt = 5L))
        val bench = routines[0].exercises[0]
        dao.updateExercise(dao.getExercise(bench.id)!!.copy(deletedAt = 5L, updatedAt = 5L))

        val visible = routineRepository.observeRoutines().first()
        assertEquals(listOf("Push"), visible.map { it.name })
        assertEquals(4, visible[0].exercises.size)
        assertTrue(visible[0].exercises.none { it.id == bench.id })
        assertNull(routineRepository.getRoutine(legs.id))
        assertEquals(4, routineRepository.getRoutine(routines[0].id)!!.exercises.size)
        assertNull(dao.getExercise(bench.id))

        // A session started now skips the deleted exercise.
        val session = sessionRepository.startSession(routines[0].id)
        assertEquals(4, session.exercises.size)
        // Finishing can't write targets to a deleted exercise.
        assertTrue(
            runCatching {
                sessionRepository.finishSession(session.id, listOf(NextTarget(bench.id, 1, 1, 1.0)), null)
            }.isFailure,
        )
    }

    @Test
    fun softDeletedSessionsAreHidden() = runTest {
        val session = sessionRepository.startSession(push().id)
        sessionRepository.finishSession(session.id, emptyList(), null)
        val dao = db.sessionDao()
        dao.updateSession(dao.getSession(session.id)!!.copy(deletedAt = 9L, updatedAt = 9L))

        assertNull(sessionRepository.getSession(session.id))
        assertNull(sessionRepository.observeSession(session.id).first())
        assertTrue(sessionRepository.observeCompletedSessions().first().isEmpty())
    }

    @Test
    fun softDeletedInProgressSessionIsHiddenAndDoesNotBlockStarting() = runTest {
        val push = push()
        val session = sessionRepository.startSession(push.id)
        val dao = db.sessionDao()
        dao.updateSession(dao.getSession(session.id)!!.copy(deletedAt = 9L, updatedAt = 9L))

        assertNull(sessionRepository.observeInProgressSession().first())
        sessionRepository.startSession(push.id)
    }
}
