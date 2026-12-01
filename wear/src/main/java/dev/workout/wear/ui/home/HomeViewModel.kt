package dev.workout.wear.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.workout.wear.WearContainer
import dev.workout.wear.data.PhoneLink
import dev.workout.wear.protocol.WatchCommand
import dev.workout.wear.protocol.WatchRoutine
import dev.workout.wear.ui.PHONE_UNREACHABLE
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val loading: Boolean = true,
    val routines: List<WatchRoutine> = emptyList(),
    /** The routine with the session in progress; null when nothing is running. */
    val inProgressRoutineName: String? = null,
    val error: String? = null,
)

/** The routine list as the phone publishes it. Starting a session is a request, never a local write. */
class HomeViewModel(private val link: PhoneLink) : ViewModel() {

    private val error = MutableStateFlow<String?>(null)

    val uiState: StateFlow<HomeUiState> = combine(link.state, error) { state, message ->
        HomeUiState(
            loading = state == null,
            routines = state?.routines.orEmpty(),
            inProgressRoutineName = state?.session?.routineName,
            error = message,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    init {
        refresh()
    }

    fun start(routineId: String) = send(WatchCommand.Start(routineId))

    fun refresh() = send(WatchCommand.RequestState)

    private fun send(command: WatchCommand) {
        viewModelScope.launch {
            error.value = if (link.send(command)) null else PHONE_UNREACHABLE
        }
    }

    companion object {
        fun factory(container: WearContainer): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { HomeViewModel(container.phoneLink) }
            }
    }
}
