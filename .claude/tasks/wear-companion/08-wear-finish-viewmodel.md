# Task 08: Watch: Finish ViewModel

Feature: `wear-companion`. This task is one part of `.claude/tasks/wear-companion/plan.md`. Build only this part.

## Goal
The watch's Finish step: show each exercise's next-time target (prefilled by the phone in `WatchSessionExercise.next`), let the user nudge each value, then Save (finish the session on the phone) or Discard (two taps).

## Context
- `wear/src/main/java/dev/workout/wear/ui/home/HomeViewModel.kt`, `session/SessionViewModel.kt` (task 07): follow the same patterns (`PhoneLink`, private Mutex for sends, `PHONE_UNREACHABLE` in `ui/WatchText.kt`, companion `factory(container)`).
- `WatchNextTarget` and `WatchCommand.Finish` / `Discard` in `shared/src/main/java/dev/workout/wear/protocol/`.
- Phone equivalent for the step rules: `app/src/main/java/dev/workout/ui/finish/FinishViewModel.kt` (`onSetsStep`, `onRepsStep`, `onWeightStep`, ...). `MIN_SETS` there is 1.
- Test helpers: `wear/src/test/java/dev/workout/wear/testing/` (`FakePhoneLink`, `MainDispatcherRule`, `Fixtures.kt`).

## Changes
1. `wear/src/main/java/dev/workout/wear/ui/finish/FinishViewModel.kt`:
   ```kotlin
   data class FinishItem(
       val exerciseId: String, val name: String, val kind: ExerciseKind,
       val sets: Int, val reps: Int, val weight: Double,
       val durationSec: Int, val distance: Double, val incline: Double,
       val intervalSec: Int, val yards: Int,
   )
   data class FinishUiState(
       val loading: Boolean = true,
       val sessionId: String? = null,
       val routineName: String = "",
       val items: List<FinishItem> = emptyList(),
       val saving: Boolean = false,
       val confirmDiscard: Boolean = false,
       val error: String? = null,
   )
   class FinishViewModel(private val link: PhoneLink) : ViewModel() {
       val uiState: StateFlow<FinishUiState>
       fun stepSets(exerciseId: String, delta: Int)      // max(1, sets + delta)
       fun stepReps(exerciseId: String, delta: Int)      // max(0, reps + delta); swim count too
       fun stepWeight(exerciseId: String, steps: Int)    // Weight.normalize(weight + steps * Weight.STEP)
       fun stepDuration(exerciseId: String, steps: Int)  // max(0, durationSec + steps * Cardio.TIME_STEP_SEC)
       fun stepDistance(exerciseId: String, steps: Int)  // Cardio.normalizeDistance(distance + steps * Cardio.DISTANCE_STEP)
       fun stepIncline(exerciseId: String, steps: Int)   // Cardio.normalizeIncline(incline + steps * Cardio.INCLINE_STEP)
       fun stepInterval(exerciseId: String, steps: Int)  // max(0, intervalSec + steps * Swim.INTERVAL_STEP_SEC)
       fun stepYards(exerciseId: String, steps: Int)     // Swim.normalizeYards(yards + steps * Swim.YARDS_STEP)
       fun save()
       fun discard()
   }
   ```
   - Initialise **once**, from the first state with a session: `items` = the session's exercises that have `next != null`, in order, each copying `next`'s values (name and kind from the exercise). Later states don't overwrite the items (local edits are kept). `uiState` is a `MutableStateFlow` you update; `loading = false` once initialised, or once a state arrives with no session.
   - Steps change only local state; nothing is sent.
   - `save()`: ignore if `saving` or `sessionId == null`. Set `saving = true`, send `Finish(sessionId, items.map { WatchNextTarget(it.exerciseId, it.sets, it.reps, it.weight, it.durationSec, it.distance, it.incline, it.intervalSec, it.yards) })`. On false: `saving = false, error = PHONE_UNREACHABLE`. On true: leave `saving = true` (the session disappearing from the state navigates away; that's task 09).
   - `discard()`: if `!confirmDiscard` → `confirmDiscard = true` (nothing sent). Else send `Discard(sessionId)`; false → `error = PHONE_UNREACHABLE`, `confirmDiscard = false`.
   - Any step call resets `confirmDiscard` to false.

## Tests (required)
- `wear/src/test/java/dev/workout/wear/ui/FinishViewModelTest.kt` (FakePhoneLink, Turbine, MainDispatcherRule):
  - `itemsPrefilledFromNext`: weights exercise with next 3×8 @ 140 → one item with those values.
  - `exercisesWithoutNextAreLeftOut`.
  - `laterStateDoesNotOverwriteEdits`: stepReps +1, then emit a new state with a different `next` → reps still the edited value.
  - `stepsClamp`: sets never below 1; reps, duration, interval never below 0; weight +1 → +5 lb.
  - `cardioAndSwimSteps`: distance +1 → +0.1; incline +1 → +0.5; yards +1 → +25.
  - `saveSendsFinishWithEditedTargets`: edit, save → `sent` last is `Finish(sessionId, [...edited...])`, `saving` true.
  - `saveTwiceSendsOnce`.
  - `saveUnreachable`: `reachable = false` → `saving` false, error set.
  - `discardNeedsTwoTaps`: first `discard()` sends nothing and `confirmDiscard` true; second sends `Discard(sessionId)`.
  - `stepResetsDiscardConfirm`.
  - `noSessionStopsLoading`: state with `session = null` → `loading` false, items empty.

## Constraints
- No new dependencies. Only files under `wear/`.
- Existing tests may change only where listed here: none (you may add helpers to `Fixtures.kt`).

## Done when
- Gate passes: the command is given in your prompt.
- Every item in Changes and Tests is done, and nothing beyond them.
