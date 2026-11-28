package dev.workout.data

import dev.workout.domain.model.NextTarget
import dev.workout.testing.DatabaseTest
import dev.workout.testing.rawRow
import dev.workout.testing.rawRows
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Every write sets updatedAt from the injected Clock. */
@RunWith(RobolectricTestRunner::class)
class UpdatedAtTest : DatabaseTest() {

    private fun tick(): Long {
        clock.advanceMillis(1_000)
        return clock.millis()
    }

    @Test
    fun seedingSetsCreatedAtAndUpdatedAt() = runTest {
        val t = clock.millis()
        seed()
        (db.rawRows("routine") + db.rawRows("exercise")).forEach {
            assertEquals(t, it.createdAt)
            assertEquals(t, it.updatedAt)
            assertEquals(null, it.deletedAt)
        }
    }

    @Test
    fun startSessionSetsTimestampsOnEveryRow() = runTest {
        val routines = seed()
        val t = tick()
        sessionRepository.startSession(routines[0].id)
        (db.rawRows("session") + db.rawRows("session_exercise") + db.rawRows("session_set")).forEach {
            assertEquals(t, it.createdAt)
            assertEquals(t, it.updatedAt)
        }
        assertEquals(t, db.rawRows("session").single()["startedAt"])
    }

    @Test
    fun setWritesUpdateUpdatedAt() = runTest {
        val session = sessionRepository.startSession(push().id)
        val bench = session.exercises[0]
        val (s1, s2, s3) = bench.sets

        var t = tick()
        sessionRepository.updateSetReps(s1.id, 7)
        assertEquals(t, db.rawRow("session_set", s1.id).updatedAt)

        t = tick()
        sessionRepository.updateSetWeight(s1.id, 140.0)
        // The edited set and the carried-down sets all change.
        listOf(s1, s2, s3).forEach { assertEquals(t, db.rawRow("session_set", it.id).updatedAt) }

        t = tick()
        sessionRepository.setSetCompleted(s2.id, true)
        assertEquals(t, db.rawRow("session_set", s2.id).updatedAt)

        t = tick()
        sessionRepository.addSet(bench.id)
        val added = db.rawRows("session_set").single { it.createdAt == t }
        assertEquals(t, added.updatedAt)

        t = tick()
        sessionRepository.removeSet(s1.id)
        val removed = db.rawRow("session_set", s1.id)
        assertEquals(t, removed.updatedAt)
        assertEquals(t, removed.deletedAt)
        // Renumbered sets were written too.
        listOf(s2, s3).forEach { assertEquals(t, db.rawRow("session_set", it.id).updatedAt) }
        assertEquals(t, added.let { db.rawRow("session_set", it["id"] as String) }.updatedAt)
    }

    @Test
    fun sessionWritesUpdateUpdatedAt() = runTest {
        val push = push()
        val first = sessionRepository.startSession(push.id)

        var t = tick()
        sessionRepository.updateNotes(first.id, "note")
        assertEquals(t, db.rawRow("session", first.id).updatedAt)

        t = tick()
        sessionRepository.discardSession(first.id)
        assertEquals(t, db.rawRow("session", first.id).updatedAt)

        val second = sessionRepository.startSession(push.id)
        val exercise = push.exercises[0]
        t = tick()
        sessionRepository.finishSession(second.id, listOf(NextTarget(exercise.id, 3, 9, 140.0)), "done")
        val session = db.rawRow("session", second.id)
        assertEquals(t, session.updatedAt)
        assertEquals(t, session["completedAt"])
        assertEquals(t, db.rawRow("exercise", exercise.id).updatedAt)
        // Exercises without a new target were not written.
        assertTrue(push.exercises.drop(1).all { db.rawRow("exercise", it.id).updatedAt < t })
    }
}
