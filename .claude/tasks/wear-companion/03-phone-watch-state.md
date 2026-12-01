# Task 03: Phone: `buildWatchState` and the suggested next target

Feature: `wear-companion`. This task is one part of `.claude/tasks/wear-companion/plan.md`. Build only this part.

## Goal
A pure function in the phone app that turns the routines and the IN_PROGRESS session into the `WatchState` DTO sent to the watch, including a suggested next-time target for each session exercise.

## Context
- DTOs: `shared/src/main/java/dev/workout/wear/protocol/WatchState.kt` (`WatchState`, `WatchRoutine`, `WatchSession`, `WatchSessionExercise`, `WatchSet`, `WatchNextTarget`).
- Domain: `app/src/main/java/dev/workout/domain/model/Routine.kt` (`Routine`, `Exercise` with current targets) and `Session.kt` (`Session`, `SessionExercise`, `SessionSet`). `SessionExercise.exerciseId` points at the routine's `Exercise.id`.
- Tests: plain JUnit is enough (no database). See `app/src/test/java/dev/workout/domain/` for style.

## Changes
1. Create `app/src/main/java/dev/workout/wear/WatchStateMapper.kt`, package `dev.workout.wear`:
   ```kotlin
   fun buildWatchState(routines: List<Routine>, session: Session?): WatchState
   fun suggestNextTarget(current: Exercise, sessionExercise: SessionExercise): WatchNextTarget
   ```
   - `routines` → `WatchRoutine(id, name, exerciseCount = exercises.size)`, same order.
   - `session` null → `session = null`. Otherwise `WatchSession(id, routineId, routineName, exercises)`; each `SessionExercise` → `WatchSessionExercise(id, exerciseId, name = exerciseName, kind, sets, next)`. Sets map field by field to `WatchSet` (all targets and all logged values, same order).
   - `next`: find the routine with `id == session.routineId` in `routines`, then the exercise with `id == sessionExercise.exerciseId`; if either is missing, `next = null`; else `suggestNextTarget(exercise, sessionExercise)`.
   - `suggestNextTarget`: let `done` = the **last** set in `sessionExercise.sets` with `completed == true` (may be null). Start from the exercise's current targets: `sets = targetSets, reps = targetReps, weight = targetWeight, durationSec = targetDurationSec, distance = targetDistance, incline = targetIncline, intervalSec = targetIntervalSec, yards = targetYards`. Then override with `done`'s logged value when it is non-null, depending on `sessionExercise.kind`:
     - WEIGHTS: `reps`, `weight`.
     - CARDIO: `durationSec`, `distance`, `incline`.
     - SWIM: `reps` (the count), `intervalSec`.
     `sets` and `yards` are never overridden.

## Tests (required)
- `app/src/test/java/dev/workout/wear/WatchStateMapperTest.kt` (build `Routine`/`Exercise`/`Session` objects by hand):
  - `mapsRoutinesInOrderWithExerciseCount`: 2 routines (3 and 1 exercises), no session → 2 `WatchRoutine`s in order with counts 3 and 1, `session == null`.
  - `mapsSessionSetsFieldByField`: a session with one weights exercise, 2 sets (one completed with reps 10, weight 135.0; one not, nulls) → `WatchSet`s carry ids, numbers, completed flags, targets and logged values.
  - `weightsNextUsesLastCheckedSet`: target 3×10 @ 135; sets: #1 completed reps 10 w 135, #2 completed reps 8 w 140, #3 unchecked reps 12 w 150 → next sets 3, reps 8, weight 140.0.
  - `weightsNextFallsBackToTargetWhenNothingChecked`: no completed sets → reps/weight = current targets.
  - `weightsNextKeepsTargetForNullLoggedValue`: last checked set has reps 9 and weight null → reps 9, weight = target weight.
  - `cardioNextUsesLoggedValues`: target 1800 s / 3.0 mi / 2.0 %; checked set did 2100 s, 3.5 mi, incline null → 2100, 3.5, 2.0.
  - `swimNextUsesCountAndInterval`: target count 10, 100 yd, 100 s; checked set reps 12, interval 95 → reps 12, intervalSec 95, yards 100.
  - `nextIsNullWhenExerciseLeftRoutine`: session exercise whose `exerciseId` isn't in the routine → `next == null`.
  - `nextIsNullWhenRoutineMissing`: session's routineId not in `routines` → every `next == null`.

## Constraints
- No new dependencies. Pure Kotlin, no Android classes.
- Existing tests may change only where listed here: none.

## Done when
- Gate passes: the command is given in your prompt.
- Every item in Changes and Tests is done, and nothing beyond them.
