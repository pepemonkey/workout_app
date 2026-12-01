# Task 03: Session repository swim support

Feature: `swim-exercises`. This task is one part of `.claude/tasks/swim-exercises/plan.md`. Build only this part.

## Goal
Sessions handle swim exercises as a single entry: start copies swim targets, the interval can be logged and cleared, checking fills from the target, add/remove set is rejected, and finishing writes swim next-time targets.

## Context
Tasks 01–02 added `ExerciseKind.SWIM`, `Swim` (`domain/model/Swim.kt`), `LoggedField.INTERVAL`, `NextTarget.intervalSec/yards`, and the entity/domain fields `targetIntervalSec`, `targetYards` (exercise + session set) and `intervalSec` (session set). Swim count uses `targetReps` / `reps`.

Read first:
- `data/repository/RoomSessionRepository.kt` (all cardio handling: `startSession`, `updateSetIncline`, `clearSetValue`, `setSetCompleted`, `addSet`, `removeSet`, `finishSession`, `isCardio`)
- `domain/repository/SessionRepository.kt`
- Tests: `app/src/test/java/dev/workout/data/CardioRepositoryTest.kt` (copy its style), `SessionRepositoryTest.kt`
- Any fake `SessionRepository` in tests (search `: SessionRepository` under `app/src/test`); it must implement the new method.

## Changes
1. `domain/repository/SessionRepository.kt`: add
   ```kotlin
   /** Swim interval done, whole seconds (>= 0). */
   suspend fun updateSetInterval(setId: String, intervalSec: Int)
   ```
   next to `updateSetIncline`, with KDoc in the same style.
2. `data/repository/RoomSessionRepository.kt`:
   - Replace `isCardio(...)` with a helper that tells "single entry" kinds: `private suspend fun isSingleEntry(sessionExerciseId: String): Boolean` = kind is CARDIO or SWIM. Keep a way to know the exact kind where needed (e.g. `private suspend fun kindOf(sessionExerciseId: String): ExerciseKind?`).
   - `startSession`: a SWIM exercise gets exactly 1 set with `targetReps = exercise.targetReps`, `targetWeight = 0.0`, `targetIntervalSec = exercise.targetIntervalSec`, `targetYards = exercise.targetYards`, cardio targets 0. WEIGHTS and CARDIO behave exactly as now (both set the new swim fields to 0).
   - `updateSetInterval`: `require(intervalSec >= 0)`, same pattern as `updateSetDuration` (no write if unchanged; sets `updatedAt`).
   - `clearSetValue`: `LoggedField.INTERVAL -> set.copy(intervalSec = null)`.
   - `setSetCompleted`: when checking a SWIM entry: `reps = set.reps ?: set.targetReps`, `intervalSec = set.intervalSec ?: set.targetIntervalSec`. Never overwrite entered values. Cardio and weights unchanged.
   - `addSet` and `removeSet`: reject SWIM too (`require`, message "A cardio or swim exercise has a single entry").
   - `finishSession`: for a SWIM exercise keep `targetSets` (like cardio); `targetReps = target.reps`; `targetIntervalSec = target.intervalSec ?: exercise.targetIntervalSec`; `targetYards = target.yards?.let(Swim::normalizeYards) ?: exercise.targetYards`. Also `require` that `(target.intervalSec ?: 0) >= 0`. Weights/cardio unchanged.
3. Any test fake implementing `SessionRepository`: add `updateSetInterval` (record the call or no-op, matching how the fake handles `updateSetIncline`).

## Tests (required)
Create `app/src/test/java/dev/workout/data/SwimSessionRepositoryTest.kt` (same setup as `CardioRepositoryTest.kt`). Routine with one SWIM exercise: targetReps 10, targetYards 100, targetIntervalSec 100.
- `startSessionCreatesOneSwimEntryWithTargets`: one set, setNumber 1, targetReps 10, targetYards 100, targetIntervalSec 100, reps null, intervalSec null, kind SWIM.
- `checkingEmptySwimEntryFillsFromTarget`: `setSetCompleted(id, true)` → completed, reps 10, intervalSec 100.
- `checkingKeepsEnteredValues`: `updateSetReps(id, 8)`, `updateSetInterval(id, 110)`, then check → reps 8, intervalSec 110.
- `updateAndClearInterval`: update to 95 → 95 and `updatedAt` from clock; `clearSetValue(id, LoggedField.INTERVAL)` → null.
- `negativeIntervalIsRejected`: `updateSetInterval(id, -5)` throws `IllegalArgumentException`.
- `addAndRemoveSetRejectedForSwim`: both throw `IllegalArgumentException`; still one set.
- `finishWritesSwimNextTargets`: finish with `NextTarget(exerciseId, sets = 4, reps = 12, weight = 0.0, intervalSec = 95, yards = 50)` → exercise has targetSets 1, targetReps 12, targetIntervalSec 95, targetYards 50.
- `finishWithNullSwimValuesKeepsStored`: `NextTarget(exerciseId, 1, 10, 0.0)` → interval 100 and yards 100 unchanged.

## Constraints
- Weights and cardio behaviour must not change; all existing tests pass unchanged.
- Existing tests may change only where listed here: test fakes implementing `SessionRepository` (add the new method only).

## Done when
- Gate passes: the command is given in your prompt.
- Every item in Changes and Tests is done, and nothing beyond them.
