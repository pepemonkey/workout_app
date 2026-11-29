package dev.workout.ui.routines

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.workout.AppContainer
import dev.workout.domain.repository.RoutineRepository
import dev.workout.domain.repository.SessionAlreadyInProgressException
import dev.workout.domain.repository.SessionRepository
import dev.workout.ui.LastDone
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RoutineItem(
    val id: String,
    val name: String,
    val exerciseCount: Int,
    /** "Last done: yesterday", or "Not done yet". */
    val lastDone: String = LastDone.NEVER,
    /** Finished at least once in the current Sunday-to-Saturday week. */
    val doneThisWeek: Boolean = false,
)

data class ResumeCard(
    val sessionId: String,
    val routineName: String,
    val startedAt: Instant,
    val zoneId: ZoneId,
)

/** The routine the user tapped while another session was in progress. */
data class PendingStart(val routineId: String, val routineName: String)

data class RoutinesUiState(
    val loading: Boolean = true,
    val routines: List<RoutineItem> = emptyList(),
    val resume: ResumeCard? = null,
    /** Non-null while the "resume or discard" dialog is showing. */
    val pendingStart: PendingStart? = null,
    /** One-off navigation: open this session, then call [RoutinesViewModel.onNavigated]. */
    val openSessionId: String? = null,
    val busy: Boolean = false,
)

private data class Transient(
    val pendingStart: PendingStart? = null,
    val openSessionId: String? = null,
    val busy: Boolean = false,
)

class RoutinesViewModel(
    private val routineRepository: RoutineRepository,
    private val sessionRepository: SessionRepository,
    private val clock: Clock,
) : ViewModel() {

    private val transient = MutableStateFlow(Transient())

    val uiState: StateFlow<RoutinesUiState> = combine(
        routineRepository.observeRoutines(),
        sessionRepository.observeInProgressSession(),
        sessionRepository.observeLastCompletedByRoutine(),
        transient,
    ) { routines, inProgress, lastCompleted, t ->
        val now = clock.instant()
        RoutinesUiState(
            loading = false,
            routines = routines.map {
                RoutineItem(
                    id = it.id,
                    name = it.name,
                    exerciseCount = it.exercises.size,
                    lastDone = LastDone.label(lastCompleted[it.id], now, clock.zone),
                    doneThisWeek = LastDone.isThisWeek(lastCompleted[it.id], now, clock.zone),
                )
            },
            resume = inProgress?.let { ResumeCard(it.id, it.routineName, it.startedAt, it.zoneId) },
            pendingStart = t.pendingStart,
            openSessionId = t.openSessionId,
            busy = t.busy,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RoutinesUiState())

    fun onRoutineClick(routineId: String) {
        val state = uiState.value
        if (state.busy) return
        val routine = state.routines.firstOrNull { it.id == routineId } ?: return
        if (state.resume != null) {
            transient.update { it.copy(pendingStart = PendingStart(routine.id, routine.name)) }
            return
        }
        start(routine.id, routine.name)
    }

    fun onResumeClick() {
        val resume = uiState.value.resume ?: return
        transient.update { it.copy(openSessionId = resume.sessionId, pendingStart = null) }
    }

    /** Dialog: keep the in-progress session and open it. */
    fun onResumeExisting() = onResumeClick()

    /** Dialog: discard the in-progress session and start the tapped routine. */
    fun onDiscardAndStart() {
        val pending = uiState.value.pendingStart ?: return
        val existing = uiState.value.resume
        transient.update { it.copy(busy = true, pendingStart = null) }
        viewModelScope.launch {
            try {
                if (existing != null) sessionRepository.discardSession(existing.sessionId)
                val session = sessionRepository.startSession(pending.routineId)
                transient.update { it.copy(openSessionId = session.id) }
            } catch (e: SessionAlreadyInProgressException) {
                transient.update { it.copy(pendingStart = pending) }
            } finally {
                transient.update { it.copy(busy = false) }
            }
        }
    }

    fun onDismissDialog() {
        transient.update { it.copy(pendingStart = null) }
    }

    fun onNavigated() {
        transient.update { it.copy(openSessionId = null) }
    }

    private fun start(routineId: String, routineName: String) {
        transient.update { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                val session = sessionRepository.startSession(routineId)
                transient.update { it.copy(openSessionId = session.id) }
            } catch (e: SessionAlreadyInProgressException) {
                // Another session appeared since the screen last updated: ask what to do.
                transient.update { it.copy(pendingStart = PendingStart(routineId, routineName)) }
            } finally {
                transient.update { it.copy(busy = false) }
            }
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { RoutinesViewModel(container.routineRepository, container.sessionRepository, container.clock) }
        }
    }
}
