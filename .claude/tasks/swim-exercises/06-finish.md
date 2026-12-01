# Task 06: Finish screen swim

Feature: `swim-exercises`. This task is one part of `.claude/tasks/swim-exercises/plan.md`. Build only this part.

## Goal
The Finish screen shows a swim exercise's logged entry and lets the user set "Next time" Count, Yards and Interval, which Save writes to the exercise.

## Context
Tasks 01–05 added `ExerciseKind.SWIM`, `Swim` (`domain/model/Swim.kt`: `YARDS_STEP`, `INTERVAL_STEP_SEC`, `normalizeYards`), `Exercise.targetIntervalSec / targetYards`, `NextTarget.intervalSec / yards` (null = keep stored), and repository support. Swim count is `reps`. `SetText.did(set, SWIM)` gives "9 @ 1:45".

Read first:
- `ui/finish/FinishViewModel.kt` (`FinishItem`, `load()`, cardio handlers, `onSave` target building, `SavedTarget`)
- `ui/finish/FinishScreen.kt` (the "Checked"/"N of M sets checked" text, `CardioNextTime`, `LabeledStepper`, the screen's callback parameters and where they're wired from the ViewModel)
- `app/src/test/java/dev/workout/ui/FinishViewModelTest.kt`, `CardioViewModelTest.kt`, `ProcessDeathTest.kt`

## Changes
1. `FinishViewModel.kt`:
   - `FinishItem`: add `val intervalSec: Int = 0`, `val yards: Int = 0` (swim "Next time").
   - `load()`: `intervalSec = current.targetIntervalSec`, `yards = current.targetYards`.
   - Handlers: `onIntervalChange(exerciseId, intervalSec: Int)` (coerceAtLeast 0), `onIntervalStep(exerciseId, steps)` (± `Swim.INTERVAL_STEP_SEC`, min 0), `onYardsChange(exerciseId, yards: Int)` (`Swim.normalizeYards`), `onYardsStep(exerciseId, steps)` (± `Swim.YARDS_STEP`, normalized). Count uses `onRepsChange/onRepsStep`.
   - `onSave`: for SWIM build `NextTarget(it.exerciseId, it.sets, it.reps, it.weight, intervalSec = it.intervalSec, yards = it.yards)` (named args). CARDIO and WEIGHTS unchanged.
   - `SavedTarget`: add `val intervalSec: Int = 0`, `val yards: Int = 0` (defaults keep old saved state decodable); update `applyTo` and `of`.
2. `FinishScreen.kt`:
   - The checked text: SWIM behaves like CARDIO ("Checked" / "Not checked").
   - "Next time": `if (CARDIO) CardioNextTime(...) else if (SWIM) SwimNextTime(...) else {weights}`.
   - New `@Composable private fun SwimNextTime(item, onRepsChange, onRepsStep, onYardsChange, onYardsStep, onIntervalChange, onIntervalStep)` with `LabeledStepper` rows "Count" (int >= 0), "Yards" (int >= 0), "Interval" (`Cardio.formatTimeField(item.intervalSec)`, Ascii keyboard, `Cardio::parseTime`).
   - Add the four new callbacks to the screen's parameters and wire them from the ViewModel the same way the incline callbacks are wired.

## Tests (required)
Create `app/src/test/java/dev/workout/ui/SwimFinishViewModelTest.kt` (same setup as `FinishViewModelTest.kt` / `CardioViewModelTest.kt`). Routine with one SWIM exercise: reps 10, yards 100, interval 100; start a session.
- `loadsSwimNextTimeFromTargets`: item kind SWIM, reps 10, yards 100, intervalSec 100.
- `stepsAndChanges`: `onIntervalStep(+1)` → 105; `onYardsStep(-1)` → 75; `onYardsChange(-5)` → 0; `onIntervalChange(90)` → 90.
- `saveWritesSwimTargets`: set reps 12, yards 50, interval 95, `onSave()` → `saved` true, routine exercise has targetReps 12, targetYards 50, targetIntervalSec 95, targetSets 1.
- `swimNextTimeSurvivesProcessDeath`: following the pattern in `ProcessDeathTest.kt`, change interval to 90 and yards to 50, rebuild the ViewModel with the same `SavedStateHandle` → item shows 90 and 50.

## Constraints
- No new dependencies. Weights and cardio Finish behaviour unchanged.
- Existing tests may change only where listed here: none.

## Done when
- Gate passes: the command is given in your prompt.
- Every item in Changes and Tests is done, and nothing beyond them.
