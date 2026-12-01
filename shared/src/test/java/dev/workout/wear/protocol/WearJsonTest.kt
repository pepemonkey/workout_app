package dev.workout.wear.protocol

import dev.workout.domain.model.ExerciseKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class WearJsonTest {

    @Test
    fun everyCommandRoundTrips() {
        val commands = listOf(
            WatchCommand.RequestState,
            WatchCommand.Start(routineId = "r1"),
            WatchCommand.SetCompleted(setId = "set1", completed = false),
            WatchCommand.SetCompleted(setId = "set2", completed = true),
            WatchCommand.UpdateReps(setId = "set1", reps = 12),
            WatchCommand.UpdateWeight(setId = "set1", weight = 137.5),
            WatchCommand.UpdateDuration(setId = "set2", durationSec = 1830),
            WatchCommand.UpdateDistance(setId = "set2", distance = 3.25),
            WatchCommand.UpdateIncline(setId = "set2", incline = 2.5),
            WatchCommand.UpdateInterval(setId = "set3", intervalSec = 245),
            WatchCommand.Finish(
                sessionId = "s1",
                targets = listOf(
                    WatchNextTarget(
                        exerciseId = "e1",
                        sets = 4,
                        reps = 9,
                        weight = 142.5,
                        durationSec = 1800,
                        distance = 3.25,
                        incline = 2.5,
                        intervalSec = 245,
                        yards = 50,
                    ),
                    WatchNextTarget(exerciseId = "e2", sets = 1, reps = 20, weight = 0.0),
                ),
            ),
            WatchCommand.Discard(sessionId = "s1"),
        )
        val seen = commands.map { WearJson.decodeCommand(WearJson.encodeCommand(it)) }
        commands.forEachIndexed { index, command ->
            val decoded = seen[index]
            assertNotNull("$command should decode", decoded)
            assertEquals(command, decoded)
        }
        assertEquals(
            "all 11 command kinds covered",
            setOf(
                "request_state", "start", "set_completed", "update_reps", "update_weight",
                "update_duration", "update_distance", "update_incline", "update_interval",
                "finish", "discard",
            ),
            commands.map { kindOf(it) }.toSet(),
        )
    }

    @Test
    fun stateRoundTrips() {
        val state = fixtureState()
        val decoded = WearJson.decodeState(WearJson.encodeState(state))
        assertNotNull(decoded)
        assertEquals(state, decoded)
    }

    @Test
    fun stateWithoutSessionRoundTrips() {
        val state = WatchState(
            routines = listOf(WatchRoutine(id = "r1", name = "Push Day", exerciseCount = 3)),
            session = null,
        )
        val decoded = WearJson.decodeState(WearJson.encodeState(state))
        assertNotNull(decoded)
        assertEquals(state, decoded)
    }

    @Test
    fun commandJsonHasTypeDiscriminator() {
        val text = String(WearJson.encodeCommand(WatchCommand.Start("r1")), StandardCharsets.UTF_8)
        assertTrue("got $text", text.contains("\"type\":\"start\""))
        assertTrue("got $text", text.contains("\"routineId\":\"r1\""))
    }

    @Test
    fun garbageDecodesToNull() {
        assertNull(WearJson.decodeCommand("nope".toByteArray(StandardCharsets.UTF_8)))
        assertNull(WearJson.decodeState(byteArrayOf(1, 2, 3)))
        assertNull(WearJson.decodeState("{}".toByteArray(StandardCharsets.UTF_8)))
        assertNull(WearJson.decodeCommand("""{"type":"teleport","setId":"set1"}""".toByteArray(StandardCharsets.UTF_8)))
    }

    @Test
    fun unknownFieldsAreIgnored() {
        val state = fixtureState()
        val encoded = String(WearJson.encodeState(state), StandardCharsets.UTF_8)
        val withExtra = encoded.replaceFirst("{", """{"future":1,""")
        assertTrue("got $withExtra", withExtra.contains("""{"future":1,"""))
        val decoded = WearJson.decodeState(withExtra.toByteArray(StandardCharsets.UTF_8))
        assertNotNull(decoded)
        assertEquals(state, decoded)
    }

    @Test
    fun isDoneIsComputed() {
        val allDone = weightsExercise().copy(sets = listOf(wSet(1, completed = true), wSet(2, completed = true)))
        val noneDone = weightsExercise().copy(sets = listOf(wSet(1, completed = false), wSet(2, completed = false)))
        val partlyDone = weightsExercise().copy(sets = listOf(wSet(1, completed = true), wSet(2, completed = false)))
        val noSets = weightsExercise().copy(sets = emptyList())

        assertTrue(allDone.isDone)
        assertFalse(noneDone.isDone)
        assertFalse(partlyDone.isDone)
        assertFalse(noSets.isDone)

        // Computed, so it never goes on the wire.
        val state = fixtureState().copy(
            session = fixtureState().session!!.copy(exercises = listOf(allDone)),
        )
        val text = String(WearJson.encodeState(state), StandardCharsets.UTF_8)
        assertFalse("got $text", text.contains("isDone"))
    }

    private fun kindOf(command: WatchCommand): String = when (command) {
        is WatchCommand.RequestState -> "request_state"
        is WatchCommand.Start -> "start"
        is WatchCommand.SetCompleted -> "set_completed"
        is WatchCommand.UpdateReps -> "update_reps"
        is WatchCommand.UpdateWeight -> "update_weight"
        is WatchCommand.UpdateDuration -> "update_duration"
        is WatchCommand.UpdateDistance -> "update_distance"
        is WatchCommand.UpdateIncline -> "update_incline"
        is WatchCommand.UpdateInterval -> "update_interval"
        is WatchCommand.Finish -> "finish"
        is WatchCommand.Discard -> "discard"
    }

    private fun fixtureState() = WatchState(
        routines = listOf(
            WatchRoutine(id = "r1", name = "Push Day", exerciseCount = 3),
            WatchRoutine(id = "r2", name = "Zone 2", exerciseCount = 1),
        ),
        session = WatchSession(
            id = "s1",
            routineId = "r1",
            routineName = "Push Day",
            exercises = listOf(weightsExercise(), cardioExercise(), swimExercise()),
        ),
    )

    private fun weightsExercise() = WatchSessionExercise(
        id = "se1",
        exerciseId = "e1",
        name = "Bench Press",
        kind = ExerciseKind.WEIGHTS,
        sets = listOf(wSet(1, completed = true), wSet(2, completed = false)),
        next = WatchNextTarget(exerciseId = "e1", sets = 3, reps = 9, weight = 142.5),
    )

    private fun wSet(number: Int, completed: Boolean) = WatchSet(
        id = "set$number",
        setNumber = number,
        completed = completed,
        targetReps = 8,
        targetWeight = 135.0,
        reps = if (completed) 10 else null,
        weight = if (completed) 137.5 else null,
    )

    private fun cardioExercise() = WatchSessionExercise(
        id = "se2",
        exerciseId = "e2",
        name = "Treadmill",
        kind = ExerciseKind.CARDIO,
        sets = listOf(
            WatchSet(
                id = "set3",
                setNumber = 1,
                completed = true,
                targetReps = 0,
                targetWeight = 0.0,
                targetDurationSec = 1800,
                targetDistance = 3.0,
                targetIncline = 2.0,
                durationSec = 1830,
                distance = 3.25,
                incline = 2.5,
            ),
        ),
        next = WatchNextTarget(
            exerciseId = "e2",
            sets = 1,
            reps = 0,
            weight = 0.0,
            durationSec = 1830,
            distance = 3.25,
            incline = 2.5,
        ),
    )

    private fun swimExercise() = WatchSessionExercise(
        id = "se3",
        exerciseId = "e3",
        name = "200s",
        kind = ExerciseKind.SWIM,
        sets = listOf(
            WatchSet(
                id = "set4",
                setNumber = 1,
                completed = false,
                targetReps = 0,
                targetWeight = 0.0,
                targetIntervalSec = 240,
                targetYards = 100,
            ),
        ),
        next = null,
    )
}
