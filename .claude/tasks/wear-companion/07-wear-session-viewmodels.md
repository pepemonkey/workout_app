# Task 07: Watch: text helpers, Home, Session and SetEditor ViewModels

Feature: `wear-companion`. This task is one part of `.claude/tasks/wear-companion/plan.md`. Build only this part.

## Goal
The watch's logic for picking a routine, stepping through exercises one at a time, and editing a set. All writes go to the phone as `WatchCommand`s through `PhoneLink`. No UI in this task.

## Context
- `wear/src/main/java/dev/workout/wear/data/PhoneLink.kt`, `WearContainer.kt`, `WearApp.kt` (task 06).
- DTOs and commands: `shared/src/main/java/dev/workout/wear/protocol/` (`WatchState`, `WatchSession`, `WatchSessionExercise` (has `isDone`), `WatchSet`, `WatchCommand`).
- Value helpers (in `:shared`, package `dev.workout.domain.model`): `Weight` (`STEP` = 5.0, `normalize`, `format`, `formatNumber`), `Cardio` (`TIME_STEP_SEC`, `DISTANCE_STEP`, `INCLINE_STEP`, `normalizeDistance`, `normalizeIncline`, `formatTime`, `formatDistanceWithUnit`, `formatInclineWithUnit`), `Swim` (`INTERVAL_STEP_SEC`, `formatTarget`, `formatInterval`).
- Phone equivalent of the text helper: `app/src/main/java/dev/workout/ui/SetText.kt` (`target`). Copy its formatting rules.
- Phone ViewModel factory pattern: bottom of `app/src/main/java/dev/workout/ui/session/SessionViewModel.kt`.
- Test helpers: `wear/src/test/java/dev/workout/wear/testing/FakePhoneLink.kt`, `MainDispatcherRule.kt` (`awaitUntil`).

## Changes
Shared constant: `const val PHONE_UNREACHABLE = "Phone not reachable"` in `wear/src/main/java/dev/workout/wear/ui/WatchText.kt`.

1. `wear/src/main/java/dev/workout/wear/ui/WatchText.kt` — `object WatchText`:
   - `fun target(set: WatchSet, kind: ExerciseKind): String` — same rules as phone `SetText.target`: WEIGHTS `"10 × 135"`; CARDIO `formatTime(targetDurationSec)` + `" · 3 mi"` if distance > 0 + `" · 2% incline"` if incline > 0; SWIM `Swim.formatTarget(targetReps, targetYards, targetIntervalSec)`.
   - `fun logged(set: WatchSet, kind: ExerciseKind): String` — same format but each value is the logged one if non-null, else the target one.
   - `fun exerciseTarget(exercise: WatchSessionExercise): String` — if every set has the same `target(...)`: WEIGHTS `"${sets.size} × " + target + " lb"` (e.g. `"3 × 10 × 135 lb"`), other kinds just the target; if targets differ or there are no sets: `""`.
2. `wear/src/main/java/dev/workout/wear/ui/home/HomeViewModel.kt`:
   ```kotlin
   data class HomeUiState(val loading: Boolean = true, val routines: List<WatchRoutine> = emptyList(), val error: String? = null)
   class HomeViewModel(private val link: PhoneLink) : ViewModel() {
       val uiState: StateFlow<HomeUiState>   // loading = link.state is null; routines from it; error from a private MutableStateFlow
       fun start(routineId: String)          // send(Start(routineId)); false → error = PHONE_UNREACHABLE; true → error = null
       fun refresh()                         // send(RequestState); false → error = PHONE_UNREACHABLE; true → error = null
   }
   ```
   `init { refresh() }`. Companion `factory(container: WearContainer)`.
3. `wear/src/main/java/dev/workout/wear/ui/session/SessionViewModel.kt`:
   ```kotlin
   data class SessionUiState(
       val loading: Boolean = true,
       val sessionId: String? = null,
       val routineName: String = "",
       val exercise: WatchSessionExercise? = null,
       val index: Int = 0,          // 0-based index of [exercise]
       val count: Int = 0,
       val error: String? = null,
   ) { val hasPrevious: Boolean get() = index > 0; val isLast: Boolean get() = count > 0 && index == count - 1 }
   class SessionViewModel(private val link: PhoneLink) : ViewModel() {
       val uiState: StateFlow<SessionUiState>
       fun next(); fun previous()
       fun toggleSet(setId: String, completed: Boolean)   // send(SetCompleted(setId, completed)); false → error
   }
   ```
   - Selection is kept by **exercise id** in a private `MutableStateFlow<String?>`. In `init`, collect `link.state`: whenever there is a session and the selected id is null or not one of its exercises, select the first exercise that isn't `isDone`, or the last exercise if all are done. Once selected, a state update (e.g. a set becoming checked) must **not** move the selection.
   - `uiState` = combine(link.state, selected, error): no session → `loading = (state == null)`, other fields default. With a session → fill all fields for the selected exercise.
   - `next()`/`previous()` move to the neighbour exercise; no-op at the ends.
   - Sends go through a private `Mutex` so they reach the phone in order.
   - Companion `factory(container: WearContainer)`.
4. `wear/src/main/java/dev/workout/wear/ui/seteditor/SetEditorViewModel.kt`:
   ```kotlin
   data class SetEditorUiState(
       val loading: Boolean = true,
       val missing: Boolean = false,        // session present but no such set
       val exerciseName: String = "",
       val kind: ExerciseKind = ExerciseKind.WEIGHTS,
       val setNumber: Int = 0,
       val reps: Int = 0, val weight: Double = 0.0,
       val durationSec: Int = 0, val distance: Double = 0.0, val incline: Double = 0.0,
       val intervalSec: Int = 0,
       val closed: Boolean = false,         // one-off: navigate back
       val error: String? = null,
   )
   class SetEditorViewModel(private val link: PhoneLink, private val setId: String) : ViewModel() {
       val uiState: StateFlow<SetEditorUiState>
       fun stepReps(delta: Int)        // reps = max(0, reps + delta); send UpdateReps(setId, reps)   (swim count uses this too)
       fun stepWeight(steps: Int)      // weight = Weight.normalize(weight + steps * Weight.STEP); send UpdateWeight
       fun stepDuration(steps: Int)    // max(0, durationSec + steps * Cardio.TIME_STEP_SEC); send UpdateDuration
       fun stepDistance(steps: Int)    // Cardio.normalizeDistance(distance + steps * Cardio.DISTANCE_STEP); send UpdateDistance
       fun stepIncline(steps: Int)     // Cardio.normalizeIncline(incline + steps * Cardio.INCLINE_STEP); send UpdateIncline
       fun stepInterval(steps: Int)    // max(0, intervalSec + steps * Swim.INTERVAL_STEP_SEC); send UpdateInterval
       fun done()                      // send SetCompleted(setId, true); true → closed = true; false → error
   }
   ```
   - Values are initialised **once**, from the first state that contains the set: each field = logged value if non-null, else the target (reps ← reps ?: targetReps, weight ← weight ?: targetWeight, durationSec, distance, incline, intervalSec likewise). Later states don't overwrite local values (so quick taps never jump back). If a state has a session but no set with that id → `missing = true, loading = false`.
   - The local value updates immediately on each step; the command carries the absolute new value. A failed send sets `error = PHONE_UNREACHABLE` (the local value stays).
   - Sends go through a private `Mutex` (in order).
   - Companion `factory(container: WearContainer, setId: String)`.

## Tests (required)
Use `FakePhoneLink`, `MainDispatcherRule`, Turbine, `runTest`. Build `WatchState`s by hand in a small test fixture helper (e.g. `wear/src/test/java/dev/workout/wear/testing/Fixtures.kt` with `weightsExercise(...)`, `cardioExercise(...)`, `swimExercise(...)`, `stateWith(...)`).
- `wear/src/test/java/dev/workout/wear/ui/WatchTextTest.kt`: weights target `"10 × 135"`; cardio with zero distance/incline `"30:00"` and with both `"30:00 · 3 mi · 2% incline"`; swim `"10 × 100 yd @ 1:40"`; `logged` uses logged values and falls back per field; `exerciseTarget` shared (`"3 × 10 × 135 lb"`) and differing (`""`).
- `wear/src/test/java/dev/workout/wear/ui/HomeViewModelTest.kt`: `loadingUntilState`; `showsRoutines`; `initSendsRequestState`; `startSendsStart`; `startUnreachableSetsError`; `refreshClearsErrorWhenReachable`.
- `wear/src/test/java/dev/workout/wear/ui/SessionViewModelTest.kt`: `opensOnFirstNotDoneExercise` (ex1 done, ex2 not → index 1); `allDoneOpensLast`; `nextAndPreviousMoveAndStopAtEnds` (hasPrevious/isLast flags); `selectionStaysWhenExerciseBecomesDone` (emit a new state where the selected exercise is now done → index unchanged); `toggleSendsSetCompleted`; `toggleUnreachableSetsError`; `noSessionNotLoadingWhenStateArrived`.
- `wear/src/test/java/dev/workout/wear/ui/SetEditorViewModelTest.kt`: `initFromLoggedElseTarget` (reps logged 8, weight null target 135 → 8 and 135.0); `stepRepsSendsAbsolute` (+1 twice from 8 → sends UpdateReps 9 then 10); `repsNeverNegative`; `stepWeightUsesFivePoundSteps` (135 → +1 → 140.0, sends UpdateWeight 140.0); `cardioSteps` (duration +1 → +60 s; distance +1 → +0.1 normalized; incline −1 from 0 → 0.0); `swimIntervalStep` (+1 → +5 s); `laterStateDoesNotOverwriteLocalValues`; `doneSendsCompletedAndCloses`; `missingSet`; `unreachableSetsError`.

## Constraints
- No new dependencies. Only files under `wear/`.
- No business logic in composables (none written in this task anyway).
- Existing tests may change only where listed here: none.

## Done when
- Gate passes: the command is given in your prompt.
- Every item in Changes and Tests is done, and nothing beyond them.
