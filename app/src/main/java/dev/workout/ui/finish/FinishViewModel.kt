package dev.workout.ui.finish

import androidx.lifecycle.ViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.workout.AppContainer
import dev.workout.domain.model.Cardio
import dev.workout.domain.model.ExerciseKind
import dev.workout.domain.model.NextTarget
import dev.workout.domain.model.SessionStatus
import dev.workout.domain.model.Swim
import dev.workout.domain.model.Weight
import dev.workout.domain.model.SessionSet
import dev.workout.domain.repository.RoutineRepository
import dev.workout.domain.repository.SessionRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** One exercise's "Next time" values, as shown and edited on the Finish screen. */
data class FinishItem(
    val exerciseId: String,
    val name: String,
    val checkedSets: Int,
    val totalSets: Int,
    /** What was logged, in set order, shown read-only. */
    val logged: List<SessionSet>,
    val sets: Int,
    val reps: Int,
    val weight: Double,
    val kind: ExerciseKind = ExerciseKind.WEIGHTS,
    /** Cardio "Next time" time, whole seconds. */
    val durationSec: Int = 0,
    /** Cardio "Next time" distance, miles. */
    val distance: Double = 0.0,
    /** Cardio "Next time" incline, percent. */
    val incline: Double = 0.0,
    /** Swim "Next time" interval, whole seconds. */
    val intervalSec: Int = 0,
    /** Swim "Next time" yards per rep. */
    val yards: Int = 0,
)

data class FinishUiState(
    val loading: Boolean = true,
    val routineName: String = "",
    val items: List<FinishItem> = emptyList(),
    val notes: String = "",
    val saving: Boolean = false,
    /** One-off navigation after a successful save. */
    val saved: Boolean = false,
    /** One-off navigation when the session can no longer be finished (e.g. discarded elsewhere). */
    val exitToRoutines: Boolean = false,
    val error: String? = null,
)

/**
 * The "Next time" values start at the exercise's current targets and are edited locally; nothing is
 * written to the targets until Save. Notes are saved to the session as they're typed, so going back
 * to the Session screen (or killing the app) keeps them.
 */
class FinishViewModel(
    private val sessionId: String,
    private val sessionRepository: SessionRepository,
    private val routineRepository: RoutineRepository,
    private val writeScope: CoroutineScope,
    /** Holds the edited "Next time" values, so they survive the process being killed in the background. */
    private val savedState: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(FinishUiState())
    val uiState: StateFlow<FinishUiState> = _uiState.asStateFlow()

    private val writeLock = Mutex()

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val session = sessionRepository.getSession(sessionId)
        if (session == null || session.status != SessionStatus.IN_PROGRESS) {
            _uiState.update { it.copy(loading = false, exitToRoutines = true) }
            return
        }
        val exercises = routineRepository.getRoutine(session.routineId)?.exercises.orEmpty()
            .associateBy { it.id }
        val restored = restoredTargets()
        val items = session.exercises.mapNotNull { sessionExercise ->
            // An exercise removed from the routine since the session started has no targets to update.
            val current = exercises[sessionExercise.exerciseId] ?: return@mapNotNull null
            FinishItem(
                exerciseId = current.id,
                name = sessionExercise.exerciseName,
                checkedSets = sessionExercise.sets.count { it.completed },
                totalSets = sessionExercise.sets.size,
                logged = sessionExercise.sets,
                // "Next time" starts at the current targets, whatever was logged.
                sets = current.targetSets,
                reps = current.targetReps,
                weight = current.targetWeight,
                kind = sessionExercise.kind,
                durationSec = current.targetDurationSec,
                distance = current.targetDistance,
                incline = current.targetIncline,
                intervalSec = current.targetIntervalSec,
                yards = current.targetYards,
            ).let { item -> restored[item.exerciseId]?.applyTo(item) ?: item }
        }
        _uiState.update {
            it.copy(
                loading = false,
                routineName = session.routineName,
                items = items,
                notes = session.notes.orEmpty(),
            )
        }
    }

    fun onSetsChange(exerciseId: String, sets: Int) = updateItem(exerciseId) {
        it.copy(sets = sets.coerceAtLeast(MIN_SETS))
    }

    fun onSetsStep(exerciseId: String, delta: Int) = updateItem(exerciseId) {
        it.copy(sets = (it.sets + delta).coerceAtLeast(MIN_SETS))
    }

    fun onRepsChange(exerciseId: String, reps: Int) = updateItem(exerciseId) {
        it.copy(reps = reps.coerceAtLeast(0))
    }

    fun onRepsStep(exerciseId: String, delta: Int) = updateItem(exerciseId) {
        it.copy(reps = (it.reps + delta).coerceAtLeast(0))
    }

    fun onWeightChange(exerciseId: String, weight: Double) = updateItem(exerciseId) {
        it.copy(weight = Weight.normalize(weight))
    }

    fun onWeightStep(exerciseId: String, steps: Int) = updateItem(exerciseId) {
        it.copy(weight = Weight.normalize(it.weight + steps * Weight.STEP))
    }

    fun onDurationChange(exerciseId: String, durationSec: Int) = updateItem(exerciseId) {
        it.copy(durationSec = durationSec.coerceAtLeast(0))
    }

    fun onDurationStep(exerciseId: String, steps: Int) = updateItem(exerciseId) {
        it.copy(durationSec = (it.durationSec + steps * Cardio.TIME_STEP_SEC).coerceAtLeast(0))
    }

    fun onDistanceChange(exerciseId: String, distance: Double) = updateItem(exerciseId) {
        it.copy(distance = Cardio.normalizeDistance(distance))
    }

    fun onDistanceStep(exerciseId: String, steps: Int) = updateItem(exerciseId) {
        it.copy(distance = Cardio.normalizeDistance(it.distance + steps * Cardio.DISTANCE_STEP))
    }

    fun onInclineChange(exerciseId: String, incline: Double) = updateItem(exerciseId) {
        it.copy(incline = Cardio.normalizeIncline(incline))
    }

    fun onInclineStep(exerciseId: String, steps: Int) = updateItem(exerciseId) {
        it.copy(incline = Cardio.normalizeIncline(it.incline + steps * Cardio.INCLINE_STEP))
    }

    /** Swim count uses [onRepsChange] and [onRepsStep]. */
    fun onIntervalChange(exerciseId: String, intervalSec: Int) = updateItem(exerciseId) {
        it.copy(intervalSec = intervalSec.coerceAtLeast(0))
    }

    fun onIntervalStep(exerciseId: String, steps: Int) = updateItem(exerciseId) {
        it.copy(intervalSec = (it.intervalSec + steps * Swim.INTERVAL_STEP_SEC).coerceAtLeast(0))
    }

    fun onYardsChange(exerciseId: String, yards: Int) = updateItem(exerciseId) {
        it.copy(yards = Swim.normalizeYards(yards))
    }

    fun onYardsStep(exerciseId: String, steps: Int) = updateItem(exerciseId) {
        it.copy(yards = Swim.normalizeYards(it.yards + steps * Swim.YARDS_STEP))
    }

    fun onNotesChange(notes: String) {
        _uiState.update { it.copy(notes = notes) }
        writeScope.launch(start = CoroutineStart.UNDISPATCHED) {
            writeLock.withLock {
                runCatching { sessionRepository.updateNotes(sessionId, notes) }
            }
        }
    }

    /** Saves in one transaction: COMPLETED + completedAt + notes, and the new targets. */
    fun onSave() {
        val state = _uiState.value
        if (state.loading || state.saving || state.saved) return
        _uiState.update { it.copy(saving = true, error = null) }
        val targets = state.items.map {
            when (it.kind) {
                ExerciseKind.CARDIO ->
                    NextTarget(it.exerciseId, it.sets, it.reps, it.weight, it.durationSec, it.distance, it.incline)
                ExerciseKind.SWIM ->
                    NextTarget(
                        it.exerciseId,
                        it.sets,
                        it.reps,
                        it.weight,
                        intervalSec = it.intervalSec,
                        yards = it.yards,
                    )
                ExerciseKind.WEIGHTS -> NextTarget(it.exerciseId, it.sets, it.reps, it.weight)
            }
        }
        writeScope.launch(start = CoroutineStart.UNDISPATCHED) {
            writeLock.withLock {
                try {
                    sessionRepository.finishSession(sessionId, targets, _uiState.value.notes)
                    _uiState.update { it.copy(saving = false, saved = true) }
                } catch (e: IllegalStateException) {
                    _uiState.update { it.copy(saving = false, exitToRoutines = true) }
                } catch (e: IllegalArgumentException) {
                    _uiState.update { it.copy(saving = false, error = "Couldn't save this workout.") }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Anything unexpected (e.g. a disk error). The save is one transaction, so nothing
                    // was half-written; the workout stays in progress and Save can be tried again.
                    _uiState.update {
                        it.copy(saving = false, error = "Couldn't save this workout. Try again.")
                    }
                }
            }
        }
    }

    fun onNavigated() {
        _uiState.update { it.copy(saved = false, exitToRoutines = false) }
    }

    private fun updateItem(exerciseId: String, change: (FinishItem) -> FinishItem) {
        val state = _uiState.updateAndGet { state ->
            state.copy(items = state.items.map { if (it.exerciseId == exerciseId) change(it) else it })
        }
        savedState[TARGETS_KEY] = json.encodeToString(state.items.associate { it.exerciseId to SavedTarget.of(it) })
    }

    private fun restoredTargets(): Map<String, SavedTarget> = savedState.get<String>(TARGETS_KEY)
        ?.let { runCatching { json.decodeFromString<Map<String, SavedTarget>>(it) }.getOrNull() }
        .orEmpty()

    @Serializable
    private data class SavedTarget(
        val sets: Int,
        val reps: Int,
        val weight: Double,
        val durationSec: Int,
        val distance: Double,
        val incline: Double = 0.0,
        // Defaults keep target state saved before swim existed decodable.
        val intervalSec: Int = 0,
        val yards: Int = 0,
    ) {
        fun applyTo(item: FinishItem) =
            item.copy(
                sets = sets,
                reps = reps,
                weight = weight,
                durationSec = durationSec,
                distance = distance,
                incline = incline,
                intervalSec = intervalSec,
                yards = yards,
            )

        companion object {
            fun of(item: FinishItem) =
                SavedTarget(
                    item.sets,
                    item.reps,
                    item.weight,
                    item.durationSec,
                    item.distance,
                    item.incline,
                    item.intervalSec,
                    item.yards,
                )
        }
    }

    companion object {
        /** "Next time" needs at least one set, or the next session would start empty. */
        const val MIN_SETS = 1
        private const val TARGETS_KEY = "nextTargets"
        private val json = Json { ignoreUnknownKeys = true }

        fun factory(container: AppContainer, sessionId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    FinishViewModel(
                        sessionId,
                        container.sessionRepository,
                        container.routineRepository,
                        container.applicationScope,
                        createSavedStateHandle(),
                    )
                }
            }
    }
}
