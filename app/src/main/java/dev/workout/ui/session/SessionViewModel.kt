package dev.workout.ui.session

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.workout.AppContainer
import dev.workout.domain.model.Cardio
import dev.workout.domain.model.LoggedField
import dev.workout.domain.model.SessionExercise
import dev.workout.domain.model.SessionSet
import dev.workout.domain.model.SessionStatus
import dev.workout.domain.model.Swim
import dev.workout.domain.model.Weight
import dev.workout.domain.repository.SessionRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class SessionUiState(
    val loading: Boolean = true,
    val routineName: String = "",
    val exercises: List<SessionExercise> = emptyList(),
    val showDiscardConfirm: Boolean = false,
    /** One-off navigation to the Finish screen. */
    val openFinish: Boolean = false,
    /** One-off navigation back to Routines (after discard, or if the session is no longer in progress). */
    val exitToRoutines: Boolean = false,
)

private data class Transient(
    val showDiscardConfirm: Boolean = false,
    val openFinish: Boolean = false,
    val exitToRoutines: Boolean = false,
)

/**
 * Every edit is written to the database immediately. Writes run one at a time, in the order the
 * user made them, on [writeScope] (the application scope in the app) so leaving the screen can't
 * cancel a pending write.
 */
class SessionViewModel(
    private val sessionId: String,
    private val repository: SessionRepository,
    private val writeScope: CoroutineScope,
) : ViewModel() {

    private val transient = MutableStateFlow(Transient())
    private val writeLock = Mutex()

    val uiState: StateFlow<SessionUiState> = combine(
        repository.observeSession(sessionId),
        transient,
    ) { session, t ->
        val gone = session == null || session.status != SessionStatus.IN_PROGRESS
        SessionUiState(
            loading = false,
            routineName = session?.routineName.orEmpty(),
            exercises = session?.exercises.orEmpty(),
            showDiscardConfirm = t.showDiscardConfirm && !gone,
            openFinish = t.openFinish && !gone,
            exitToRoutines = t.exitToRoutines || gone,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SessionUiState())

    fun onRepsChange(setId: String, reps: Int) = write {
        repository.updateSetReps(setId, reps.coerceAtLeast(0))
    }

    fun onRepsStep(setId: String, delta: Int) = write {
        val set = currentSet(setId) ?: return@write
        repository.updateSetReps(setId, ((set.reps ?: set.targetReps) + delta).coerceAtLeast(0))
    }

    fun onWeightChange(setId: String, weight: Double) = write {
        repository.updateSetWeight(setId, Weight.normalize(weight))
    }

    fun onWeightStep(setId: String, steps: Int) = write {
        val set = currentSet(setId) ?: return@write
        repository.updateSetWeight(setId, Weight.normalize((set.weight ?: set.targetWeight) + steps * Weight.STEP))
    }

    /** The did-field was emptied: back to "not logged". */
    fun onClear(setId: String, field: LoggedField) = write {
        repository.clearSetValue(setId, field)
    }

    fun onDurationChange(setId: String, durationSec: Int) = write {
        repository.updateSetDuration(setId, durationSec.coerceAtLeast(0))
    }

    /** Steps the time by whole minutes, starting from the target when nothing is logged. */
    fun onDurationStep(setId: String, steps: Int) = write {
        val set = currentSet(setId) ?: return@write
        val base = set.durationSec ?: set.targetDurationSec
        repository.updateSetDuration(setId, (base + steps * Cardio.TIME_STEP_SEC).coerceAtLeast(0))
    }

    fun onDistanceChange(setId: String, distance: Double) = write {
        repository.updateSetDistance(setId, Cardio.normalizeDistance(distance))
    }

    fun onDistanceStep(setId: String, steps: Int) = write {
        val set = currentSet(setId) ?: return@write
        val base = set.distance ?: set.targetDistance
        repository.updateSetDistance(setId, Cardio.normalizeDistance(base + steps * Cardio.DISTANCE_STEP))
    }

    fun onInclineChange(setId: String, incline: Double) = write {
        repository.updateSetIncline(setId, Cardio.normalizeIncline(incline))
    }

    /** Steps the incline by 0.5%, starting from the target when nothing is logged. */
    fun onInclineStep(setId: String, steps: Int) = write {
        val set = currentSet(setId) ?: return@write
        val base = set.incline ?: set.targetIncline
        repository.updateSetIncline(setId, Cardio.normalizeIncline(base + steps * Cardio.INCLINE_STEP))
    }

    fun onIntervalChange(setId: String, intervalSec: Int) = write {
        repository.updateSetInterval(setId, intervalSec.coerceAtLeast(0))
    }

    /** Steps the interval by 5 seconds, starting from the target when nothing is logged. */
    fun onIntervalStep(setId: String, steps: Int) = write {
        val set = currentSet(setId) ?: return@write
        val base = set.intervalSec ?: set.targetIntervalSec
        repository.updateSetInterval(setId, (base + steps * Swim.INTERVAL_STEP_SEC).coerceAtLeast(0))
    }

    fun onCheckedChange(setId: String, checked: Boolean) = write {
        repository.setSetCompleted(setId, checked)
    }

    fun onAddSet(sessionExerciseId: String) = write {
        repository.addSet(sessionExerciseId)
    }

    fun onRemoveSet(setId: String) = write {
        repository.removeSet(setId)
    }

    /** Finish works whether or not every set is checked. */
    fun onFinishClick() {
        transient.update { it.copy(openFinish = true) }
    }

    fun onDiscardClick() {
        transient.update { it.copy(showDiscardConfirm = true) }
    }

    fun onDiscardDismiss() {
        transient.update { it.copy(showDiscardConfirm = false) }
    }

    fun onDiscardConfirm() {
        transient.update { it.copy(showDiscardConfirm = false) }
        write {
            repository.discardSession(sessionId)
            transient.update { it.copy(exitToRoutines = true) }
        }
    }

    fun onNavigated() {
        transient.update { it.copy(openFinish = false, exitToRoutines = false) }
    }

    /** Reads the stored set, so steps that land before the UI refreshes still add up. */
    private suspend fun currentSet(setId: String): SessionSet? =
        repository.getSession(sessionId)?.exercises?.flatMap { it.sets }?.firstOrNull { it.id == setId }

    /**
     * Starting undispatched takes the (fair) lock in call order, so writes apply in the order the
     * user made them. A rejected write (e.g. the set was just removed) is dropped.
     */
    private fun write(block: suspend () -> Unit): Job =
        writeScope.launch(start = CoroutineStart.UNDISPATCHED) {
            writeLock.withLock {
                try {
                    block()
                } catch (e: IllegalArgumentException) {
                    // Stale id; the UI will refresh from the database.
                } catch (e: IllegalStateException) {
                    // Session is no longer in progress; uiState sends the user back to Routines.
                }
            }
        }

    companion object {
        fun factory(container: AppContainer, sessionId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    SessionViewModel(sessionId, container.sessionRepository, container.applicationScope)
                }
            }
    }
}
