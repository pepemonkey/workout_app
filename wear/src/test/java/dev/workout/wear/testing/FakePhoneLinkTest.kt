package dev.workout.wear.testing

import dev.workout.wear.protocol.WatchCommand
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Proves the `:wear` unit-test setup works and pins the fake the ViewModel tests build on. */
class FakePhoneLinkTest {

    @Test
    fun recordsSentCommands() = runTest {
        val link = FakePhoneLink()
        val first = WatchCommand.Start(routineId = "r1")
        val second = WatchCommand.SetCompleted(setId = "s1", completed = true)

        assertTrue(link.send(first))
        assertTrue(link.send(second))

        assertEquals(listOf(first, second), link.sent)
    }

    @Test
    fun unreachableReturnsFalse() = runTest {
        val link = FakePhoneLink()
        link.reachable = false

        assertFalse(link.send(WatchCommand.RequestState))

        assertTrue(link.sent.isEmpty())
    }
}
