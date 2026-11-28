package dev.workout.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.workout.AppContainer
import dev.workout.domain.model.ExerciseDraft
import dev.workout.domain.model.RoutineDraft
import dev.workout.domain.model.Weight
import dev.workout.domain.repository.RoutineInUseException
import dev.workout.domain.repository.RoutineRepository
import dev.workout.domain.repository.SessionRepository
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One exercise row in the editor. [key] is stable for the UI; [id] is null until it's saved. */
data class ExerciseRow(
    val key: String,
    val id: String?,
    val name: String,
    val sets: Int,
    val reps: Int,
    val weight: Double,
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
            setDraft(name = "", exercises = emptyList(), loading = false)
            return
        }
        val routine = routineRepository.getRoutine(routineId)
        if (routine == null) {
            _uiState.update { it.copy(loading = false, notFound = true) }
            return
        }
        val locked = sessionRepository.observeInProgressSession().first()?.routineId == routineId
        val rows = routine.exercises.map {
            ExerciseRow(it.id, it.id, it.name, it.targetSets, it.targetReps, it.targetWeight)
        }
        original = draftOf(routine.name, rows)
        _uiState.update { it.copy(locked = locked) }
        setDraft(name = routine.name, exercises = rows, loading = false)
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
        _uiState.update { state ->
            if (state.loading || state.locked || state.notFound) return@update state
            change(state).withDerived()
        }
    }

    private fun setDraft(name: String, exercises: List<ExerciseRow>, loading: Boolean) {
        _uiState.update { it.copy(name = name, exercises = exercises, loading = loading).withDerived() }
    }

    private fun RoutineEditorUiState.withDerived(): RoutineEditorUiState {
        val draft = draftOf(name, exercises)
        return copy(dirty = draft != original, problems = draft.problems(), error = null)
    }

    private fun draftOf(name: String, rows: List<ExerciseRow>) = RoutineDraft(
        name = name,
        exercises = rows.map { ExerciseDraft(it.id, it.name, it.sets, it.reps, it.weight) },
    )

    companion object {
        const val DEFAULT_SETS = 3
        const val DEFAULT_REPS = 10

        fun factory(container: AppContainer, routineId: String?): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                RoutineEditorViewModel(routineId, container.routineRepository, container.sessionRepository)
            }
        }
    }
}
