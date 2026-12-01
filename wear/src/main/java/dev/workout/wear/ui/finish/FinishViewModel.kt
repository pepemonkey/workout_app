package dev.workout.wear.ui.finish

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.workout.domain.model.Cardio
import dev.workout.domain.model.ExerciseKind
import dev.workout.domain.model.Swim
import dev.workout.domain.model.Weight
import dev.workout.wear.WearContainer
import dev.workout.wear.data.PhoneLink
import dev.workout.wear.protocol.WatchCommand
import dev.workout.wear.protocol.WatchNextTarget
import dev.workout.wear.protocol.WatchState
import dev.workout.wear.ui.PHONE_UNREACHABLE
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * One exercise's "Next time" values as edited on the watch. Every field is there for every kind; the
 * screen shows the ones its [kind] uses.
 */
data class FinishItem(
    /** The routine exercise id, which is what [WatchNextTarget.exerciseId] is matched on. */
    val exerciseId: String,
    val name: String,
    val kind: ExerciseKind,
    val sets: Int,
    val reps: Int,
    val weight: Double,
    val durationSec: Int,
    val distance: Double,
    val incline: Double,
    val intervalSec: Int,
    val yards: Int,
)

data class FinishUiState(
    val loading: Boolean = true,
    val sessionId: String? = null,
    val routineName: String = "",
    val items: List<FinishItem> = emptyList(),
    val saving: Boolean = false,
    /** The first Discard tap asked; the next one actually discards. */
    val confirmDiscard: Boolean = false,
    val error: String? = null,
)

/**
 * The Finish step: each exercise's next-time target, prefilled with what the phone suggests and
 * editable here. Steps stay local — the phone only gets them when Save sends the whole list at once,
 * so a dropped send costs one retry instead of writing half the targets.
 */
class FinishViewModel(private val link: PhoneLink) : ViewModel() {

    private val _uiState = MutableStateFlow(FinishUiState())
    val uiState: StateFlow<FinishUiState> = _uiState.asStateFlow()
    private val sendLock = Mutex()

    /** Set once the list has been filled; from then on the numbers on screen are the watch's own. */
    private var filled = false

    init {
        viewModelScope.launch {
            link.state.collect { state -> fill(state) }
        }
    }

    /**
     * Fills the list once, from the first state carrying a session. Later states must not overwrite it:
     * one arriving mid-save would move the numbers the user just set, and the session vanishing when
     * the phone finishes it would blank the screen before the watch navigates away.
     */
    private fun fill(state: WatchState?) {
        if (filled) return
        val session = state?.session
        if (session == null) {
            // A sessionless state answers the load: there is nothing to finish. Still listening, in
            // case a session starts on the phone while the watch sits on this screen.
            if (state != null) _uiState.update { it.copy(loading = false) }
            return
        }
        filled = true
        _uiState.update {
            it.copy(
                loading = false,
                sessionId = session.id,
                routineName = session.routineName,
                // An exercise no longer in the routine has no target to update, so it isn't listed.
                items = session.exercises.mapNotNull { exercise ->
                    exercise.next?.let { target ->
                        FinishItem(
                            exerciseId = exercise.exerciseId,
                            name = exercise.name,
                            kind = exercise.kind,
                            sets = target.sets,
                            reps = target.reps,
                            weight = target.weight,
                            durationSec = target.durationSec,
                            distance = target.distance,
                            incline = target.incline,
                            intervalSec = target.intervalSec,
                            yards = target.yards,
                        )
                    }
                },
            )
        }
    }

    /** ±1 set. Never below one, or the next session would start with an empty exercise. */
    fun stepSets(exerciseId: String, delta: Int) = updateItem(exerciseId) {
        it.copy(sets = (it.sets + delta).coerceAtLeast(MIN_SETS))
    }

    /** ±1 rep. A swim exercise's count is stepped with this too. */
    fun stepReps(exerciseId: String, delta: Int) = updateItem(exerciseId) {
        it.copy(reps = (it.reps + delta).coerceAtLeast(0))
    }

    /** ±5 lb. */
    fun stepWeight(exerciseId: String, steps: Int) = updateItem(exerciseId) {
        it.copy(weight = Weight.normalize(it.weight + steps * Weight.STEP))
    }

    /** ±1 minute. */
    fun stepDuration(exerciseId: String, steps: Int) = updateItem(exerciseId) {
        it.copy(durationSec = (it.durationSec + steps * Cardio.TIME_STEP_SEC).coerceAtLeast(0))
    }

    /** ±0.1 mi. */
    fun stepDistance(exerciseId: String, steps: Int) = updateItem(exerciseId) {
        it.copy(distance = Cardio.normalizeDistance(it.distance + steps * Cardio.DISTANCE_STEP))
    }

    /** ±0.5 %. */
    fun stepIncline(exerciseId: String, steps: Int) = updateItem(exerciseId) {
        it.copy(incline = Cardio.normalizeIncline(it.incline + steps * Cardio.INCLINE_STEP))
    }

    /** ±5 s. */
    fun stepInterval(exerciseId: String, steps: Int) = updateItem(exerciseId) {
        it.copy(intervalSec = (it.intervalSec + steps * Swim.INTERVAL_STEP_SEC).coerceAtLeast(0))
    }

    /** ±25 yd. */
    fun stepYards(exerciseId: String, steps: Int) = updateItem(exerciseId) {
        it.copy(yards = Swim.normalizeYards(it.yards + steps * Swim.YARDS_STEP))
    }

    /**
     * Finishes the session on the phone with the values on screen. A send that got through leaves
     * [saving] true: the session leaving the published state is what navigates away.
     */
    fun save() {
        val state = _uiState.value
        val sessionId = state.sessionId
        if (state.saving || sessionId == null) return
        val targets = state.items.map {
            WatchNextTarget(
                exerciseId = it.exerciseId,
                sets = it.sets,
                reps = it.reps,
                weight = it.weight,
                durationSec = it.durationSec,
                distance = it.distance,
                incline = it.incline,
                intervalSec = it.intervalSec,
                yards = it.yards,
            )
        }
        _uiState.update { it.copy(saving = true, error = null) }
        send(WatchCommand.Finish(sessionId, targets))
    }

    /** Discards the session on the phone. Only reachable through a second, deliberate tap. */
    fun discard() {
        val state = _uiState.value
        val sessionId = state.sessionId ?: return
        if (!state.confirmDiscard) {
            _uiState.update { it.copy(confirmDiscard = true) }
            return
        }
        send(WatchCommand.Discard(sessionId))
    }

    /** Local only — nothing goes to the phone until [save]. Any tap cancels a pending Discard ask. */
    private fun updateItem(exerciseId: String, change: (FinishItem) -> FinishItem) {
        _uiState.update { state ->
            state.copy(
                items = state.items.map { if (it.exerciseId == exerciseId) change(it) else it },
                confirmDiscard = false,
            )
        }
    }

    /**
     * One at a time, in the order the user tapped. A send that never reached the phone unlocks the
     * buttons again and says so, so a lost Save never looks like a saved workout.
     */
    private fun send(command: WatchCommand) {
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            sendLock.withLock {
                val sent = link.send(command)
                _uiState.update {
                    it.copy(
                        error = if (sent) null else PHONE_UNREACHABLE,
                        saving = sent && it.saving,
                        confirmDiscard = false,
                    )
                }
            }
        }
    }

    companion object {
        /** Same rule as the phone: "Next time" needs at least one set. */
        const val MIN_SETS = 1

        fun factory(container: WearContainer): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { FinishViewModel(container.phoneLink) }
            }
    }
}
