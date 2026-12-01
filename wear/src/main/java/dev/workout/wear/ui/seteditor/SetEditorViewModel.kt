package dev.workout.wear.ui.seteditor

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
import dev.workout.wear.protocol.WatchSessionExercise
import dev.workout.wear.protocol.WatchSet
import dev.workout.wear.protocol.WatchState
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

data class SetEditorUiState(
    val loading: Boolean = true,
    /** The session is there but this set isn't any more (it was removed on the phone). */
    val missing: Boolean = false,
    val exerciseName: String = "",
    val kind: ExerciseKind = ExerciseKind.WEIGHTS,
    val setNumber: Int = 0,
    val reps: Int = 0,
    val weight: Double = 0.0,
    val durationSec: Int = 0,
    val distance: Double = 0.0,
    val incline: Double = 0.0,
    val intervalSec: Int = 0,
    /** One-off: the editor saved and can navigate back. */
    val closed: Boolean = false,
    val error: String? = null,
)

/**
 * Steps one set's values. Each tap changes the number on screen right away and sends the absolute
 * new value to the phone, so a missed send shows an error instead of a number that quietly moved
 * back. The values are seeded once and then belong to the watch.
 */
class SetEditorViewModel(private val link: PhoneLink, private val setId: String) : ViewModel() {

    /** The numbers on screen. Only the steppers change them. */
    private data class Values(
        val reps: Int,
        val weight: Double,
        val durationSec: Int,
        val distance: Double,
        val incline: Double,
        val intervalSec: Int,
    ) {
        companion object {
            /** What was logged where there is a logged value, otherwise the target. */
            fun of(set: WatchSet) = Values(
                reps = set.reps ?: set.targetReps,
                weight = set.weight ?: set.targetWeight,
                durationSec = set.durationSec ?: set.targetDurationSec,
                distance = set.distance ?: set.targetDistance,
                incline = set.incline ?: set.targetIncline,
                intervalSec = set.intervalSec ?: set.targetIntervalSec,
            )
        }
    }

    private val values = MutableStateFlow<Values?>(null)
    private val closed = MutableStateFlow(false)
    private val error = MutableStateFlow<String?>(null)
    private val sendLock = Mutex()

    init {
        viewModelScope.launch {
            link.state.collect { state -> seed(state) }
        }
    }

    val uiState: StateFlow<SetEditorUiState> =
        combine(link.state, values, closed, error) { state, local, isClosed, message ->
            val found = state.findSet()
            if (found == null) {
                SetEditorUiState(
                    loading = state == null,
                    missing = state?.session != null,
                    closed = isClosed,
                    error = message,
                )
            } else {
                val (exercise, set) = found
                val v = local ?: Values.of(set)
                SetEditorUiState(
                    loading = false,
                    exerciseName = exercise.name,
                    kind = exercise.kind,
                    setNumber = set.setNumber,
                    reps = v.reps,
                    weight = v.weight,
                    durationSec = v.durationSec,
                    distance = v.distance,
                    incline = v.incline,
                    intervalSec = v.intervalSec,
                    closed = isClosed,
                    error = message,
                )
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SetEditorUiState())

    /** ±1 rep. A swim set's count uses this too. */
    fun stepReps(delta: Int) {
        val base = current() ?: return
        val reps = (base.reps + delta).coerceAtLeast(0)
        values.value = base.copy(reps = reps)
        send(WatchCommand.UpdateReps(setId, reps))
    }

    /** ±5 lb. */
    fun stepWeight(steps: Int) {
        val base = current() ?: return
        val weight = Weight.normalize(base.weight + steps * Weight.STEP)
        values.value = base.copy(weight = weight)
        send(WatchCommand.UpdateWeight(setId, weight))
    }

    /** ±1 minute. */
    fun stepDuration(steps: Int) {
        val base = current() ?: return
        val durationSec = (base.durationSec + steps * Cardio.TIME_STEP_SEC).coerceAtLeast(0)
        values.value = base.copy(durationSec = durationSec)
        send(WatchCommand.UpdateDuration(setId, durationSec))
    }

    /** ±0.1 mi. */
    fun stepDistance(steps: Int) {
        val base = current() ?: return
        val distance = Cardio.normalizeDistance(base.distance + steps * Cardio.DISTANCE_STEP)
        values.value = base.copy(distance = distance)
        send(WatchCommand.UpdateDistance(setId, distance))
    }

    /** ±0.5 %. */
    fun stepIncline(steps: Int) {
        val base = current() ?: return
        val incline = Cardio.normalizeIncline(base.incline + steps * Cardio.INCLINE_STEP)
        values.value = base.copy(incline = incline)
        send(WatchCommand.UpdateIncline(setId, incline))
    }

    /** ±5 s. */
    fun stepInterval(steps: Int) {
        val base = current() ?: return
        val intervalSec = (base.intervalSec + steps * Swim.INTERVAL_STEP_SEC).coerceAtLeast(0)
        values.value = base.copy(intervalSec = intervalSec)
        send(WatchCommand.UpdateInterval(setId, intervalSec))
    }

    /** Checks the set, then closes. Stays open with an error if the phone never got it. */
    fun done() = send(WatchCommand.SetCompleted(setId, completed = true)) { closed.value = true }

    /** The set and its exercise in the latest state, or null if the watch hasn't seen them. */
    private fun WatchState?.findSet(): Pair<WatchSessionExercise, WatchSet>? =
        this?.session?.exercises?.firstNotNullOfOrNull { exercise ->
            exercise.sets.firstOrNull { it.id == setId }?.let { exercise to it }
        }

    /** Seeds from [state] the first time the set shows up; later states never overwrite the values. */
    private fun seed(state: WatchState?) {
        if (values.value != null) return
        val found = state.findSet() ?: return
        values.value = Values.of(found.second)
    }

    /** The values on screen, or null while the phone hasn't sent this set yet. */
    private fun current(): Values? {
        seed(link.state.value)
        return values.value
    }

    /** One at a time, in the order the user tapped. [onSent] runs only once the phone has it. */
    private fun send(command: WatchCommand, onSent: () -> Unit = {}): Job =
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            sendLock.withLock {
                val sent = link.send(command)
                error.value = if (sent) null else PHONE_UNREACHABLE
                if (sent) onSent()
            }
        }

    companion object {
        fun factory(container: WearContainer, setId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { SetEditorViewModel(container.phoneLink, setId) }
            }
    }
}
