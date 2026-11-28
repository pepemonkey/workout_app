package dev.workout.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.workout.AppContainer
import dev.workout.domain.model.SessionSummary
import dev.workout.domain.repository.SessionRepository
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class HistoryItem(
    val sessionId: String,
    val routineName: String,
    /** When the session was saved, in the zone where it happened. */
    val dateTime: ZonedDateTime,
    val completedSets: Int,
    val totalSets: Int,
) {
    val date: LocalDate get() = dateTime.toLocalDate()
    val setsLabel: String get() = "$completedSets of $totalSets sets"
}

data class HistoryUiState(
    val loading: Boolean = true,
    /** COMPLETED sessions, newest first. */
    val items: List<HistoryItem> = emptyList(),
) {
    val isEmpty: Boolean get() = !loading && items.isEmpty()
}

class HistoryViewModel(sessionRepository: SessionRepository) : ViewModel() {

    val uiState: StateFlow<HistoryUiState> = sessionRepository.observeCompletedSessions()
        .map { sessions -> HistoryUiState(loading = false, items = sessions.map { it.toItem() }) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUiState())

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { HistoryViewModel(container.sessionRepository) }
        }
    }
}

internal fun SessionSummary.toItem(): HistoryItem = HistoryItem(
    sessionId = id,
    routineName = routineName,
    dateTime = (completedAt ?: startedAt).atZone(zoneId),
    completedSets = completedSets,
    totalSets = totalSets,
)
