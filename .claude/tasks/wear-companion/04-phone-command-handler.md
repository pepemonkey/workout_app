# Task 04: Phone: `WatchCommandHandler`

Feature: `wear-companion`. This task is one part of `.claude/tasks/wear-companion/plan.md`. Build only this part.

## Goal
Apply a `WatchCommand` received from the watch through the existing repositories. It never throws: bad or stale commands are ignored and reported as `false`.

## Context
- Commands: `shared/src/main/java/dev/workout/wear/protocol/WatchCommand.kt`; `WatchNextTarget` in `WatchState.kt`.
- Repositories: `app/src/main/java/dev/workout/domain/repository/SessionRepository.kt` (read every method's KDoc), `RoutineRepository.kt`. Domain `NextTarget` in `domain/model/Session.kt`.
- Test base: `app/src/test/java/dev/workout/testing/DatabaseTest.kt` (in-memory Room, Robolectric, `seedLoader`, `clock`). See `app/src/test/java/dev/workout/data/SessionRepositoryTest.kt` for how tests seed and start sessions (`@RunWith(RobolectricTestRunner::class)`, `runTest`).

## Changes
1. Create `app/src/main/java/dev/workout/wear/WatchCommandHandler.kt`, package `dev.workout.wear`:
   ```kotlin
   class WatchCommandHandler(
       private val routineRepository: RoutineRepository,
       private val sessionRepository: SessionRepository,
   ) {
       /** Applies [command]. Returns false if it was ignored or failed; never throws (except CancellationException). */
       suspend fun handle(command: WatchCommand): Boolean
   }
   ```
   Mapping:
   - `RequestState` → nothing to write; return true (the publisher pushes state on its own).
   - `Start(routineId)` → if `routineRepository.getRoutine(routineId)` is null return false; else `sessionRepository.startSession(routineId)`. `SessionAlreadyInProgressException` → return false.
   - `SetCompleted` → `setSetCompleted`; `UpdateReps` → `updateSetReps`; `UpdateWeight` → `updateSetWeight`; `UpdateDuration` → `updateSetDuration`; `UpdateDistance` → `updateSetDistance`; `UpdateIncline` → `updateSetIncline`; `UpdateInterval` → `updateSetInterval`. Negative ints are clamped to 0 (`coerceAtLeast(0)`) before calling.
   - `Finish(sessionId, targets)` → load `getSession(sessionId)`; if null or status != IN_PROGRESS return false. Map each `WatchNextTarget` to `NextTarget(exerciseId, sets = max(1, sets), reps = max(0, reps), weight, durationSec, distance, incline, intervalSec, yards)` and call `finishSession(sessionId, targets, notes = session.notes)` (keep the notes typed on the phone).
   - `Discard(sessionId)` → if the session is null or not IN_PROGRESS return false; else `discardSession(sessionId)`.
   - Wrap the whole body: catch `CancellationException` and rethrow; catch any other `Exception` → `android.util.Log.w("WatchCommandHandler", ...)` and return false.

## Tests (required)
- `app/src/test/java/dev/workout/wear/WatchCommandHandlerTest.kt` (extends `DatabaseTest`, Robolectric):
  - `startStartsSession`: seed, `handle(Start(firstRoutineId))` → true, and `observeInProgressSession().first()` has that routine id.
  - `startWhileInProgressReturnsFalse`: start once, then `Start(otherRoutineId)` → false, the in-progress session is still the first one.
  - `startUnknownRoutineReturnsFalse`: `Start("nope")` → false, no session.
  - `setCompletedFillsFromTarget`: start, `SetCompleted(firstSetId, true)` → that set is completed with reps/weight = its targets.
  - `updateRepsAndWeight`: `UpdateReps(setId, 12)`, `UpdateWeight(setId, 140.0)` → stored.
  - `negativeRepsClampToZero`: `UpdateReps(setId, -3)` → reps 0.
  - `cardioAndSwimUpdates`: using a seeded or created routine with a cardio and a swim exercise (create one via `routineRepository.createRoutine(RoutineDraft(...))` if the seed has none; read `RoutineDraft.kt`), `UpdateDuration`, `UpdateDistance`, `UpdateIncline`, `UpdateInterval` are stored on the right sets.
  - `finishWritesTargetsAndKeepsNotes`: start, `updateNotes(sessionId, "felt good")`, `Finish(sessionId, listOf(WatchNextTarget(exerciseId, sets = 4, reps = 8, weight = 145.0)))` → true; the session is COMPLETED with notes "felt good"; `getRoutine` shows that exercise at 4×8 @ 145.
  - `finishUnknownOrFinishedSessionReturnsFalse`: `Finish("nope", emptyList())` → false; finishing the same session twice → second false.
  - `discardDiscards`: `Discard(sessionId)` → true and no in-progress session; again → false.
  - `requestStateReturnsTrue`.
  - `unknownSetIdDoesNotThrow`: `UpdateReps("nope", 5)` returns a Boolean without throwing.

## Constraints
- No new dependencies. Don't change the repositories.
- Existing tests may change only where listed here: none.

## Done when
- Gate passes: the command is given in your prompt.
- Every item in Changes and Tests is done, and nothing beyond them.
