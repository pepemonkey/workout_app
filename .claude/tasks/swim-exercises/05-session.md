# Task 05: Session screen swim

Feature: `swim-exercises`. This task is one part of `.claude/tasks/swim-exercises/plan.md`. Build only this part.

## Goal
During a workout, a swim exercise shows its target with a checkbox, plus "Did count" and "Did interval" steppers that save immediately.

## Context
Tasks 01–03 added `ExerciseKind.SWIM`, `Swim` (`domain/model/Swim.kt`), `SessionSet.targetIntervalSec / targetYards / intervalSec`, `LoggedField.INTERVAL`, and `SessionRepository.updateSetInterval(setId, intervalSec)`. Swim count is `reps` / `targetReps`. `SetText.target(set, ExerciseKind.SWIM)` gives "10 × 100 yd @ 1:40".

Read first:
- `ui/session/SessionViewModel.kt` (`onDurationChange`, `onDurationStep`, `currentSet`, `write`)
- `ui/session/SessionScreen.kt` (`SessionActions`, the exercise card's `if (exercise.kind == ExerciseKind.CARDIO)` branch, `CardioEntry`, `CardioField`)
- `app/src/test/java/dev/workout/ui/CardioViewModelTest.kt` and `SessionViewModelTest.kt`

## Changes
1. `SessionViewModel.kt`:
   - `fun onIntervalChange(setId: String, intervalSec: Int)` → `repository.updateSetInterval(setId, intervalSec.coerceAtLeast(0))`.
   - `fun onIntervalStep(setId: String, steps: Int)`: base `set.intervalSec ?: set.targetIntervalSec`, writes `(base + steps * Swim.INTERVAL_STEP_SEC).coerceAtLeast(0)`. KDoc like `onDurationStep`.
   - Count uses existing `onRepsChange` / `onRepsStep` (already steps from `reps ?: targetReps`).
2. `SessionScreen.kt`:
   - Add `onIntervalChange` and `onIntervalStep` to `SessionActions` and wire them wherever `SessionActions` is built (follow how `onInclineChange`/`onInclineStep` are wired, including any `remember`).
   - In the exercise card: `if (CARDIO) {...} else if (SWIM) { exercise.sets.forEach { SwimEntry(it, actions) } } else {...weights}`.
   - New `@Composable private fun SwimEntry(set: SessionSet, actions: SessionActions)` modelled on `CardioEntry`:
     - Row: `TargetLine("Target: ${SetText.target(set, ExerciseKind.SWIM)}", Modifier.weight(1f))` + `Checkbox` with contentDescription "Done".
     - `CardioField("Did count")`: `NumberStepper` value `set.reps?.toString().orEmpty()`, Number keyboard, int >= 0, `onRepsChange` / `onRepsStep(±1)`, placeholder `set.targetReps.toString()`, `onClear = { actions.onClear(set.id, LoggedField.REPS) }`.
     - `CardioField("Did interval")`: value `set.intervalSec?.let(Cardio::formatTimeField).orEmpty()`, Ascii keyboard, `parse = Cardio::parseTime`, `onIntervalChange` / `onIntervalStep(±1)`, placeholder `Cardio.formatTimeField(set.targetIntervalSec)`, `onClear = { actions.onClear(set.id, LoggedField.INTERVAL) }`.
   - Update the KDoc of `CardioField` (it's now shared by cardio and swim rows).

## Tests (required)
Create `app/src/test/java/dev/workout/ui/SwimSessionViewModelTest.kt` (same setup as `CardioViewModelTest.kt`, real Room repository, Turbine). Routine with one SWIM exercise: reps 10, yards 100, interval 100; start a session.
- `uiStateShowsSwimEntry`: one exercise, kind SWIM, one set with targetIntervalSec 100, targetYards 100.
- `intervalStepStartsFromTarget`: `onIntervalStep(setId, 1)` → intervalSec 105; again `-1` twice → 95.
- `onIntervalChangeSaves`: `onIntervalChange(setId, 110)` → 110.
- `countStepStartsFromTarget`: `onRepsStep(setId, -1)` → reps 9.
- `clearInterval`: after setting it, `onClear(setId, LoggedField.INTERVAL)` → intervalSec null.
- `checkFillsFromTarget`: `onCheckedChange(setId, true)` → completed, reps 10, intervalSec 100.

## Constraints
- No new dependencies. Weights and cardio screens unchanged in behaviour.
- Existing tests may change only where listed here: none.

## Done when
- Gate passes: the command is given in your prompt.
- Every item in Changes and Tests is done, and nothing beyond them.
