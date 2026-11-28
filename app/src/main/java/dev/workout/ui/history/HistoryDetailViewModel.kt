package dev.workout.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.workout.AppContainer
import dev.workout.domain.model.SessionExercise
import dev.workout.domain.model.SessionStatus
import dev.workout.domain.repository.SessionRepository
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class HistoryDetailUiState(
    val loading: Boolean = true,
    /** True if the session doesn't exist or isn't COMPLETED. */
    val notFound: Boolean = false,
    val routineName: String = "",
    /** When the session was saved, in the zone where it happened. */
    val dateTime: ZonedDateTime? = null,
    val exercises: List<SessionExercise> = emptyList(),
    val notes: String? = null,
) {
    val completedSets: Int get() = exercises.sumOf { ex -> ex.sets.count { it.completed } }
    val totalSets: Int get() = exercises.sumOf { it.sets.size }
}

/** Read-only view of one completed session. */
class HistoryDetailViewModel(sessionId: String, sessionRepository: SessionRepository) : ViewModel() {

    val uiState: StateFlow<HistoryDetailUiState> = sessionRepository.observeSession(sessionId)
        .map { session ->
            if (session == null || session.status != SessionStatus.COMPLETED) {
                HistoryDetailUiState(loading = false, notFound = true)
            } else {
                HistoryDetailUiState(
                    loading = false,
                    routineName = session.routineName,
                    dateTime = (session.completedAt ?: session.startedAt).atZone(session.zoneId),
                    exercises = session.exercises,
                    notes = session.notes,
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryDetailUiState())

    companion object {
        fun factory(container: AppContainer, sessionId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { HistoryDetailViewModel(sessionId, container.sessionRepository) }
            }
    }
}
