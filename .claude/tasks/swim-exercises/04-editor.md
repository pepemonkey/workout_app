# Task 04: Routine editor swim

Feature: `swim-exercises`. This task is one part of `.claude/tasks/swim-exercises/plan.md`. Build only this part.

## Goal
The routine editor can create and edit swim exercises: a Swim kind chip and Count / Yards / Interval steppers.

## Context
Tasks 01–03 added `ExerciseKind.SWIM`, `Swim` (`domain/model/Swim.kt`: `YARDS_STEP`, `INTERVAL_STEP_SEC`, `normalizeYards`, `formatTarget`), and `ExerciseDraft.targetIntervalSec` / `targetYards`; the repository saves them. Swim count is `reps`.

Read first:
- `ui/editor/RoutineEditorViewModel.kt` (`ExerciseRow`, `load()`, `onKindChange`, cardio handlers like `onInclineChange/onInclineStep`, `draftOf`)
- `ui/editor/RoutineEditorScreen.kt` (`ExerciseCard`, the kind `FilterChip`s, the cardio stepper block, the read-only text, `Labeled`)
- `app/src/test/java/dev/workout/ui/RoutineEditorViewModelTest.kt` and `CardioViewModelTest.kt` (test style, Turbine)

## Changes
1. `RoutineEditorViewModel.kt`:
   - `ExerciseRow`: add `val intervalSec: Int = 0` (Swim interval, whole seconds) and `val yards: Int = 0` (Swim yards per rep). Defaults keep old saved drafts decodable.
   - `load()`: fill `intervalSec = it.targetIntervalSec`, `yards = it.targetYards`.
   - `draftOf`: pass `targetIntervalSec = it.intervalSec`, `targetYards = it.yards` (use named arguments for the `ExerciseDraft` constructor).
   - `onKindChange`: switching to CARDIO **or** SWIM sets `sets = RoutineDraft.MIN_SETS`. Update KDoc.
   - New handlers:
     - `fun onIntervalChange(key: String, intervalSec: Int)` → `intervalSec.coerceAtLeast(0)`
     - `fun onIntervalStep(key: String, steps: Int)` → `(it.intervalSec + steps * Swim.INTERVAL_STEP_SEC).coerceAtLeast(0)`
     - `fun onYardsChange(key: String, yards: Int)` → `Swim.normalizeYards(yards)`
     - `fun onYardsStep(key: String, steps: Int)` → `Swim.normalizeYards(it.yards + steps * Swim.YARDS_STEP)`
     - Swim count uses the existing `onRepsChange` / `onRepsStep`.
2. `RoutineEditorScreen.kt` (`ExerciseCard`):
   - Add a third `FilterChip` "Swim" selecting `ExerciseKind.SWIM`.
   - When `editable && row.kind == ExerciseKind.SWIM`, show three `Labeled` rows:
     - "Count": `NumberStepper` over `row.reps` (Number keyboard, int >= 0), `onRepsChange` / `onRepsStep(±1)`.
     - "Yards": `NumberStepper` over `row.yards` (Number keyboard, int >= 0), `onYardsChange` / `onYardsStep(±1)`.
     - "Interval": `NumberStepper` with `value = Cardio.formatTimeField(row.intervalSec)`, `keyboardType = KeyboardType.Ascii`, `parse = Cardio::parseTime`, `onIntervalChange` / `onIntervalStep(±1)`.
     Structure: `if (cardio) {...} else if (swim) {...} else if (editable) {weights...} else {read-only}` — keep the existing branches working.
   - Read-only text for swim: `"Swim · " + Swim.formatTarget(row.reps, row.yards, row.intervalSec)`.

## Tests (required)
Create `app/src/test/java/dev/workout/ui/SwimEditorViewModelTest.kt` (same setup as `CardioViewModelTest.kt` / `RoutineEditorViewModelTest.kt`):
- `switchingToSwimSetsOneSet`: add exercise (3 sets), `onKindChange(key, SWIM)` → row kind SWIM, sets 1.
- `intervalAndYardsSteps`: interval step +1 twice from 0 → 10; step −1 from 0 stays 0; yards step +1 → 25, `onYardsChange(key, -10)` → 0.
- `onIntervalChange` with 100 → row.intervalSec 100.
- `savesSwimExercise`: new routine named "Swim", one SWIM row named "Main set" with reps 10, yards 100, interval 100; `onSave()` → the repository's saved routine has a SWIM exercise with targetReps 10, targetYards 100, targetIntervalSec 100, targetSets 1.
- `editingLoadsSwimTargets`: open the editor for an existing routine with a SWIM exercise (yards 50, interval 60) → the row shows yards 50, intervalSec 60, kind SWIM, and `dirty` is false.

## Constraints
- No new dependencies. Weights and cardio editor behaviour unchanged.
- Existing tests may change only where listed here: none.

## Done when
- Gate passes: the command is given in your prompt.
- Every item in Changes and Tests is done, and nothing beyond them.
