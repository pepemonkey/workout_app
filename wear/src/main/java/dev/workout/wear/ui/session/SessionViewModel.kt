package dev.workout.wear.ui.session

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.workout.wear.WearContainer
import dev.workout.wear.data.PhoneLink
import dev.workout.wear.protocol.WatchCommand
import dev.workout.wear.protocol.WatchSessionExercise
import dev.workout.wear.ui.PHONE_UNREACHABLE
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class SessionUiState(
    val loading: Boolean = true,
    val sessionId: String? = null,
    val routineName: String = "",
    /** The exercise on screen, one at a time. */
    val exercise: WatchSessionExercise? = null,
    /** 0-based index of [exercise] in the session. */
    val index: Int = 0,
    val count: Int = 0,
    val error: String? = null,
) {
    val hasPrevious: Boolean get() = index > 0
    val isLast: Boolean get() = count > 0 && index == count - 1
}

/**
 * One exercise at a time, stepped through with Previous/Next. The place in the session is the only
 * thing the watch keeps: everything else comes from the phone.
 */
class SessionViewModel(private val link: PhoneLink) : ViewModel() {

    /** Held by id, so a state update (a set becoming checked) keeps the user where they are. */
    private val selected = MutableStateFlow<String?>(null)
    private val error = MutableStateFlow<String?>(null)
    private val sendLock = Mutex()

    init {
        viewModelScope.launch {
            link.state.collect { state -> selectDefault(state?.session?.exercises.orEmpty()) }
        }
    }

    val uiState: StateFlow<SessionUiState> = combine(link.state, selected, error) { state, selectedId, message ->
        val exercises = state?.session?.exercises.orEmpty()
        val index = exercises.indexOfFirst { it.id == selectedId }
        val session = state?.session
        if (session == null || index < 0) {
            SessionUiState(loading = state == null, error = message)
        } else {
            SessionUiState(
                loading = false,
                sessionId = session.id,
                routineName = session.routineName,
                exercise = exercises[index],
                index = index,
                count = exercises.size,
                error = message,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SessionUiState())

    fun next() = move(1)

    fun previous() = move(-1)

    fun toggleSet(setId: String, completed: Boolean) = send(WatchCommand.SetCompleted(setId, completed))

    /** Opens on the first exercise that isn't done; keeps the current pick whenever it still exists. */
    private fun selectDefault(exercises: List<WatchSessionExercise>) {
        val current = selected.value
        if (exercises.isEmpty()) {
            if (current != null) selected.value = null
            return
        }
        if (current != null && exercises.any { it.id == current }) return
        selected.value = (exercises.firstOrNull { !it.isDone } ?: exercises.last()).id
    }

    private fun move(delta: Int) {
        val exercises = link.state.value?.session?.exercises.orEmpty()
        val target = exercises.indexOfFirst { it.id == selected.value } + delta
        if (target !in exercises.indices) return
        selected.value = exercises[target].id
    }

    /** One at a time, in the order the user tapped. */
    private fun send(command: WatchCommand): Job =
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            sendLock.withLock {
                error.value = if (link.send(command)) null else PHONE_UNREACHABLE
            }
        }

    companion object {
        fun factory(container: WearContainer): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { SessionViewModel(container.phoneLink) }
            }
    }
}
