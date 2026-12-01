package dev.workout.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.workout.AppContainer
import dev.workout.domain.model.Cardio
import dev.workout.domain.model.ExerciseDraft
import dev.workout.domain.model.ExerciseKind
import dev.workout.domain.model.RoutineDraft
import dev.workout.domain.model.Swim
import dev.workout.domain.model.Weight
import dev.workout.domain.repository.RoutineInUseException
import dev.workout.domain.repository.RoutineRepository
import dev.workout.domain.repository.SessionRepository
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** One exercise row in the editor. [key] is stable for the UI; [id] is null until it's saved. */
@Serializable
data class ExerciseRow(
    val key: String,
    val id: String?,
    val name: String,
    val sets: Int,
    val reps: Int,
    val weight: Double,
    val kind: ExerciseKind = ExerciseKind.WEIGHTS,
    /** Cardio target time, whole seconds. */
    val durationSec: Int = 0,
    /** Cardio target distance, miles. */
    val distance: Double = 0.0,
    /** Cardio target incline, percent. */
    val incline: Double = 0.0,
    /** Swim interval, whole seconds. */
    val intervalSec: Int = 0,
    /** Swim yards per rep. */
    val yards: Int = 0,
)

data class RoutineEditorUiState(
    val loading: Boolean = true,
    val isNew: Boolean = true,
    val name: String = "",
    val exercises: List<ExerciseRow> = emptyList(),
    /** The routine has a workout in progress: nothing can be changed. */
    val locked: Boolean = false,
    /** The routine to edit doesn't exist (or was deleted). */
    val notFound: Boolean = false,
    /** The draft differs from what was loaded. */
    val dirty: Boolean = false,
    /** Why the draft can't be saved; empty when it can. */
    val problems: List<String> = emptyList(),
    val saving: Boolean = false,
    val showDiscardConfirm: Boolean = false,
    val showDeleteConfirm: Boolean = false,
    val error: String? = null,
    /** One-off: leave the editor (saved, deleted, discarded or nothing changed). */
    val close: Boolean = false,
) {
    val canSave: Boolean get() = !loading && !locked && !notFound && !saving && problems.isEmpty()
    val canDelete: Boolean get() = !isNew && !loading && !locked && !notFound && !saving
}

/**
 * Edits are a local draft until Save, which writes everything in one transaction.
 * [routineId] is null for a new routine.
 */
class RoutineEditorViewModel(
    private val routineId: String?,
    private val routineRepository: RoutineRepository,
    private val sessionRepository: SessionRepository,
    /** Holds the unsaved draft, so it survives the process being killed in the background. */
    private val savedState: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(RoutineEditorUiState(isNew = routineId == null))
    val uiState: StateFlow<RoutineEditorUiState> = _uiState.asStateFlow()

    /** The draft as loaded, to tell whether anything changed. */
    private var original: RoutineDraft = RoutineDraft("", emptyList())

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        if (routineId == null) {
            original = RoutineDraft("", emptyList())
            val restored = restoredDraft()
            setDraft(name = restored?.name.orEmpty(), exercises = restored?.exercises.orEmpty(), loading = false)
            return
        }
        val routine = routineRepository.getRoutine(routineId)
        if (routine == null) {
            _uiState.update { it.copy(loading = false, notFound = true) }
            return
        }
        val locked = sessionRepository.observeInProgressSession().first()?.routineId == routineId
        val rows = routine.exercises.map {
            ExerciseRow(
                key = it.id,
                id = it.id,
                name = it.name,
                sets = it.targetSets,
                reps = it.targetReps,
                weight = it.targetWeight,
                kind = it.kind,
                durationSec = it.targetDurationSec,
                distance = it.targetDistance,
                incline = it.targetIncline,
                intervalSec = it.targetIntervalSec,
                yards = it.targetYards,
            )
        }
        original = draftOf(routine.name, rows)
        _uiState.update { it.copy(locked = locked) }
        // A locked routine can't be edited, so a restored draft is dropped.
        val restored = if (locked) null else restoredDraft()
        setDraft(name = restored?.name ?: routine.name, exercises = restored?.exercises ?: rows, loading = false)
    }

    fun onNameChange(name: String) = edit { it.copy(name = name) }

    fun onExerciseNameChange(key: String, name: String) = editRow(key) { it.copy(name = name) }

    fun onSetsChange(key: String, sets: Int) = editRow(key) { it.copy(sets = sets.coerceAtLeast(RoutineDraft.MIN_SETS)) }

    fun onSetsStep(key: String, delta: Int) =
        editRow(key) { it.copy(sets = (it.sets + delta).coerceAtLeast(RoutineDraft.MIN_SETS)) }

    fun onRepsChange(key: String, reps: Int) = editRow(key) { it.copy(reps = reps.coerceAtLeast(0)) }

    fun onRepsStep(key: String, delta: Int) = editRow(key) { it.copy(reps = (it.reps + delta).coerceAtLeast(0)) }

    fun onWeightChange(key: String, weight: Double) = editRow(key) { it.copy(weight = Weight.normalize(weight)) }

    fun onWeightStep(key: String, steps: Int) =
        editRow(key) { it.copy(weight = Weight.normalize(it.weight + steps * Weight.STEP)) }

    /** Cardio and swim are one entry each, so switching to either sets the target sets to 1. */
    fun onKindChange(key: String, kind: ExerciseKind) = editRow(key) {
        if (kind == ExerciseKind.CARDIO || kind == ExerciseKind.SWIM) {
            it.copy(kind = kind, sets = RoutineDraft.MIN_SETS)
        } else {
            it.copy(kind = kind)
        }
    }

    fun onDurationChange(key: String, durationSec: Int) =
        editRow(key) { it.copy(durationSec = durationSec.coerceAtLeast(0)) }

    fun onDurationStep(key: String, steps: Int) =
        editRow(key) { it.copy(durationSec = (it.durationSec + steps * Cardio.TIME_STEP_SEC).coerceAtLeast(0)) }

    fun onDistanceChange(key: String, distance: Double) =
        editRow(key) { it.copy(distance = Cardio.normalizeDistance(distance)) }

    fun onDistanceStep(key: String, steps: Int) =
        editRow(key) { it.copy(distance = Cardio.normalizeDistance(it.distance + steps * Cardio.DISTANCE_STEP)) }

    fun onInclineChange(key: String, incline: Double) =
        editRow(key) { it.copy(incline = Cardio.normalizeIncline(incline)) }

    fun onInclineStep(key: String, steps: Int) =
        editRow(key) { it.copy(incline = Cardio.normalizeIncline(it.incline + steps * Cardio.INCLINE_STEP)) }

    /** Swim count uses [onRepsChange] and [onRepsStep]. */
    fun onIntervalChange(key: String, intervalSec: Int) =
        editRow(key) { it.copy(intervalSec = intervalSec.coerceAtLeast(0)) }

    fun onIntervalStep(key: String, steps: Int) =
        editRow(key) { it.copy(intervalSec = (it.intervalSec + steps * Swim.INTERVAL_STEP_SEC).coerceAtLeast(0)) }

    fun onYardsChange(key: String, yards: Int) = editRow(key) { it.copy(yards = Swim.normalizeYards(yards)) }

    fun onYardsStep(key: String, steps: Int) =
        editRow(key) { it.copy(yards = Swim.normalizeYards(it.yards + steps * Swim.YARDS_STEP)) }

    /** Appends a blank exercise with default targets: 3 sets of 10 at 0 lb. */
    fun onAddExercise() = edit { state ->
        state.copy(
            exercises = state.exercises + ExerciseRow(
                key = "new-" + UUID.randomUUID(),
                id = null,
                name = "",
                sets = DEFAULT_SETS,
                reps = DEFAULT_REPS,
                weight = 0.0,
            ),
        )
    }

    fun onRemoveExercise(key: String) = edit { state ->
        state.copy(exercises = state.exercises.filterNot { it.key == key })
    }

    fun onMoveUp(key: String) = move(key, -1)

    fun onMoveDown(key: String) = move(key, 1)

    fun onSave() {
        val state = _uiState.value
        if (!state.canSave) return
        _uiState.update { it.copy(saving = true, error = null) }
        val draft = draftOf(state.name, state.exercises)
        viewModelScope.launch {
            try {
                if (routineId == null) {
                    routineRepository.createRoutine(draft)
                } else {
                    routineRepository.updateRoutine(routineId, draft)
                }
                _uiState.update { it.copy(saving = false, dirty = false, close = true) }
            } catch (e: RoutineInUseException) {
                _uiState.update {
                    it.copy(saving = false, locked = true, error = "Finish or discard the workout in progress first.")
                }
            } catch (e: IllegalArgumentException) {
                _uiState.update { it.copy(saving = false, error = "Couldn't save: ${e.message}") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Unexpected (e.g. a disk error). Save is one transaction, so nothing was half-written.
                _uiState.update { it.copy(saving = false, error = "Couldn't save this routine. Try again.") }
            }
        }
    }

    /** Back: asks first if there are unsaved changes. */
    fun onBack() {
        val state = _uiState.value
        if (state.dirty && !state.locked) {
            _uiState.update { it.copy(showDiscardConfirm = true) }
        } else {
            _uiState.update { it.copy(close = true) }
        }
    }

    fun onDiscardConfirm() {
        _uiState.update { it.copy(showDiscardConfirm = false, close = true) }
    }

    fun onDiscardDismiss() {
        _uiState.update { it.copy(showDiscardConfirm = false) }
    }

    fun onDeleteClick() {
        if (_uiState.value.canDelete) _uiState.update { it.copy(showDeleteConfirm = true) }
    }

    fun onDeleteDismiss() {
        _uiState.update { it.copy(showDeleteConfirm = false) }
    }

    fun onDeleteConfirm() {
        val id = routineId ?: return
        _uiState.update { it.copy(showDeleteConfirm = false, saving = true, error = null) }
        viewModelScope.launch {
            try {
                routineRepository.deleteRoutine(id)
                _uiState.update { it.copy(saving = false, dirty = false, close = true) }
            } catch (e: RoutineInUseException) {
                _uiState.update {
                    it.copy(saving = false, locked = true, error = "Finish or discard the workout in progress first.")
                }
            } catch (e: IllegalArgumentException) {
                _uiState.update { it.copy(saving = false, notFound = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(saving = false, error = "Couldn't delete this routine. Try again.") }
            }
        }
    }

    fun onClosed() {
        _uiState.update { it.copy(close = false) }
    }

    private fun move(key: String, delta: Int) = edit { state ->
        val from = state.exercises.indexOfFirst { it.key == key }
        val to = from + delta
        if (from < 0 || to !in state.exercises.indices) return@edit state
        val list = state.exercises.toMutableList()
        list.add(to, list.removeAt(from))
        state.copy(exercises = list)
    }

    private fun editRow(key: String, change: (ExerciseRow) -> ExerciseRow) = edit { state ->
        state.copy(exercises = state.exercises.map { if (it.key == key) change(it) else it })
    }

    /** Applies a draft change unless the routine is locked, then recomputes dirty and problems. */
    private fun edit(change: (RoutineEditorUiState) -> RoutineEditorUiState) {
        val state = _uiState.updateAndGet { state ->
            if (state.loading || state.locked || state.notFound) return@updateAndGet state
            change(state).withDerived()
        }
        if (!state.loading && !state.locked && !state.notFound) {
            savedState[DRAFT_KEY] = json.encodeToString(SavedDraft(state.name, state.exercises))
        }
    }

    private fun restoredDraft(): SavedDraft? = savedState.get<String>(DRAFT_KEY)
        ?.let { runCatching { json.decodeFromString<SavedDraft>(it) }.getOrNull() }

    @Serializable
    private data class SavedDraft(val name: String, val exercises: List<ExerciseRow>)

    private fun setDraft(name: String, exercises: List<ExerciseRow>, loading: Boolean) {
        _uiState.update { it.copy(name = name, exercises = exercises, loading = loading).withDerived() }
    }

    private fun RoutineEditorUiState.withDerived(): RoutineEditorUiState {
        val draft = draftOf(name, exercises)
        return copy(dirty = draft != original, problems = draft.problems(), error = null)
    }

    private fun draftOf(name: String, rows: List<ExerciseRow>) = RoutineDraft(
        name = name,
        exercises = rows.map {
            ExerciseDraft(
                id = it.id,
                name = it.name,
                targetSets = it.sets,
                targetReps = it.reps,
                targetWeight = it.weight,
                kind = it.kind,
                targetDurationSec = it.durationSec,
                targetDistance = it.distance,
                targetIncline = it.incline,
                targetIntervalSec = it.intervalSec,
                targetYards = it.yards,
            )
        },
    )

    companion object {
        const val DEFAULT_SETS = 3
        const val DEFAULT_REPS = 10
        private const val DRAFT_KEY = "draft"
        private val json = Json { ignoreUnknownKeys = true }

        fun factory(container: AppContainer, routineId: String?): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                RoutineEditorViewModel(
                    routineId,
                    container.routineRepository,
                    container.sessionRepository,
                    createSavedStateHandle(),
                )
            }
        }
    }
}
