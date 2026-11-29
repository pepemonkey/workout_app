package dev.workout.ui

import app.cash.turbine.test
import dev.workout.domain.model.SessionStatus
import dev.workout.testing.DatabaseTest
import dev.workout.testing.MainDispatcherRule
import dev.workout.testing.awaitUntil
import dev.workout.ui.LastDone
import dev.workout.ui.routines.PendingStart
import dev.workout.ui.routines.RoutineItem
import dev.workout.ui.routines.RoutinesViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RoutinesViewModelTest : DatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun viewModel() = RoutinesViewModel(routineRepository, sessionRepository, clock)

    @Test
    fun finishingASessionUpdatesThatRoutinesLastDone() = runTest {
        val (push, legs) = seed()
        val vm = viewModel()
        vm.uiState.test {
            val before = awaitUntil { it.routines.isNotEmpty() }
            assertEquals(listOf(LastDone.NEVER, LastDone.NEVER), before.routines.map { it.lastDone })

            val session = sessionRepository.startSession(push.id)
            sessionRepository.finishSession(session.id, emptyList(), null)
            val after = awaitUntil { state -> state.routines.first { it.id == push.id }.lastDone != LastDone.NEVER }
            assertEquals("Last done: today", after.routines.first { it.id == push.id }.lastDone)
            assertEquals(LastDone.NEVER, after.routines.first { it.id == legs.id }.lastDone)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun finishingASessionChecksThatRoutinesDoneThisWeekBox() = runTest {
        val (push, legs) = seed()
        val vm = viewModel()
        vm.uiState.test {
            val before = awaitUntil { it.routines.isNotEmpty() }
            assertEquals(listOf(false, false), before.routines.map { it.doneThisWeek })

            val session = sessionRepository.startSession(push.id)
            sessionRepository.finishSession(session.id, emptyList(), null)
            val after = awaitUntil { state -> state.routines.first { it.id == push.id }.doneThisWeek }
            assertEquals(false, after.routines.first { it.id == legs.id }.doneThisWeek)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun doneThisWeekClearsOnceANewWeekStarts() = runTest {
        val (push) = seed()
        // The test clock starts on Monday 2026-11-02; finish then, and open the screen the next Sunday.
        val session = sessionRepository.startSession(push.id)
        sessionRepository.finishSession(session.id, emptyList(), null)
        clock.now = java.time.Instant.parse("2026-11-08T15:00:00Z") // Sunday 09:00 in Chicago
        viewModel().uiState.test {
            val state = awaitUntil { it.routines.isNotEmpty() && it.routines[0].lastDone != LastDone.NEVER }
            val item = state.routines.first { it.id == push.id }
            assertEquals(false, item.doneThisWeek)
            assertEquals("Last done: 6 days ago", item.lastDone)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun showsRoutinesInSortOrderWithExerciseCounts() = runTest {
        val routines = seed()
        viewModel().uiState.test {
            val state = awaitUntil { !it.loading && it.routines.isNotEmpty() }
            assertEquals(
                listOf(RoutineItem(routines[0].id, "Push", 5), RoutineItem(routines[1].id, "Legs", 5)),
                state.routines,
            )
            assertNull(state.resume)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun tappingRoutineStartsSessionAndOpensIt() = runTest {
        val push = push()
        val vm = viewModel()
        vm.uiState.test {
            awaitUntil { it.routines.isNotEmpty() }
            vm.onRoutineClick(push.id)

            val opened = awaitUntil { it.openSessionId != null }
            val session = sessionRepository.observeInProgressSession().first()!!
            assertEquals(session.id, opened.openSessionId)
            assertEquals("Push", session.routineName)

            vm.onNavigated()
            val after = awaitUntil { it.openSessionId == null && it.resume != null }
            assertEquals(session.id, after.resume!!.sessionId)
            assertEquals("Push", after.resume!!.routineName)
            assertEquals(clock.now, after.resume!!.startedAt)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun resumeCardOpensInProgressSession() = runTest {
        val session = sessionRepository.startSession(push().id)
        val vm = viewModel()
        vm.uiState.test {
            awaitUntil { it.resume != null }
            vm.onResumeClick()
            assertEquals(session.id, awaitUntil { it.openSessionId != null }.openSessionId)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun tappingRoutineWhileInProgressAsksThenResumes() = runTest {
        val (push, legs) = seed()
        val existing = sessionRepository.startSession(push.id)
        val vm = viewModel()
        vm.uiState.test {
            awaitUntil { it.resume != null && it.routines.isNotEmpty() }
            vm.onRoutineClick(legs.id)
            val asking = awaitUntil { it.pendingStart != null }
            assertEquals(PendingStart(legs.id, "Legs"), asking.pendingStart)
            assertNull(asking.openSessionId)

            vm.onResumeExisting()
            val opened = awaitUntil { it.openSessionId != null }
            assertEquals(existing.id, opened.openSessionId)
            assertNull(opened.pendingStart)
            assertEquals(existing.id, sessionRepository.observeInProgressSession().first()!!.id)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun tappingRoutineWhileInProgressCanDiscardAndStartNew() = runTest {
        val (push, legs) = seed()
        val existing = sessionRepository.startSession(push.id)
        val vm = viewModel()
        vm.uiState.test {
            awaitUntil { it.resume != null && it.routines.isNotEmpty() }
            vm.onRoutineClick(legs.id)
            awaitUntil { it.pendingStart != null }

            vm.onDiscardAndStart()
            val opened = awaitUntil { it.openSessionId != null }
            assertNotEquals(existing.id, opened.openSessionId)
            assertEquals(SessionStatus.DISCARDED, sessionRepository.getSession(existing.id)!!.status)
            val current = sessionRepository.observeInProgressSession().first()
            assertNotNull(current)
            assertEquals("Legs", current!!.routineName)
            assertEquals(current.id, opened.openSessionId)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun dismissingDialogChangesNothing() = runTest {
        val (push, legs) = seed()
        val existing = sessionRepository.startSession(push.id)
        val vm = viewModel()
        vm.uiState.test {
            awaitUntil { it.resume != null && it.routines.isNotEmpty() }
            vm.onRoutineClick(legs.id)
            awaitUntil { it.pendingStart != null }
            vm.onDismissDialog()
            val state = awaitUntil { it.pendingStart == null }
            assertNull(state.openSessionId)
            assertEquals(existing.id, state.resume!!.sessionId)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
