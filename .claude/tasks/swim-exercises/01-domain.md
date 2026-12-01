# Task 01: Swim domain model and text

Feature: `swim-exercises`. This task is one part of `.claude/tasks/swim-exercises/plan.md`. Build only this part.

## Goal
Add `SWIM` as a third exercise kind to the domain model, with its fields, a `Swim` formatting object, and swim text in `SetText`. No database or UI changes yet.

## Context
Read first:
- `app/src/main/java/dev/workout/domain/model/Cardio.kt` (holds `enum class ExerciseKind` and the `Cardio` object; copy its style)
- `domain/model/Routine.kt` (`Exercise`, `NewExercise`), `domain/model/RoutineDraft.kt` (`RoutineDraft`, `ExerciseDraft`), `domain/model/Session.kt` (`SessionSet`, `LoggedField`, `NextTarget`)
- `app/src/main/java/dev/workout/ui/SetText.kt` and its test `app/src/test/java/dev/workout/ui/SetTextTest.kt`
- `app/src/test/java/dev/workout/domain/CardioTest.kt` for test style

A swim exercise is one entry (like cardio): "count × yards @ interval", e.g. 10 × 100 yd @ 1:40. The count reuses the existing `targetReps` (target) and `reps` (logged) fields. Interval is whole seconds; yards per rep are whole yards.

## Changes
1. `domain/model/Cardio.kt`: change the enum to `enum class ExerciseKind { WEIGHTS, CARDIO, SWIM }` and update its KDoc to mention swim (count × yards @ interval, one entry).
2. Create `domain/model/Swim.kt`:
   ```kotlin
   object Swim {
       const val YARDS_STEP: Int = 25
       const val INTERVAL_STEP_SEC: Int = 5
       /** Clamps at zero. */
       fun normalizeYards(yards: Int): Int
       /** "100 yd". */
       fun formatYardsWithUnit(yards: Int): String
       /** "1:40" — same as Cardio.formatTime. */
       fun formatInterval(seconds: Int): String
       /**
        * "10 × 100 yd @ 1:40". Zero yards is left out ("10 @ 1:40"); a zero interval is left out
        * ("10 × 100 yd"); both zero gives "10".
        */
       fun formatTarget(count: Int, yards: Int, intervalSec: Int): String
   }
   ```
   Interval parsing is NOT added here: callers use `Cardio.parseTime` and `Cardio.formatTimeField`.
3. `domain/model/Routine.kt`: add to both `Exercise` and `NewExercise`, after `targetIncline`:
   `val targetIntervalSec: Int = 0` (KDoc "Swim interval, whole seconds.") and `val targetYards: Int = 0` (KDoc "Swim yards per rep."). Update the `Exercise` KDoc to describe SWIM (uses targetReps as count, targetYards, targetIntervalSec; always one set).
4. `domain/model/RoutineDraft.kt`: add to `ExerciseDraft` after `targetIncline`: `val targetIntervalSec: Int = 0`, `val targetYards: Int = 0`. In `problems()` add `"Interval can't be negative."` when any `targetIntervalSec < 0` and `"Yards can't be negative."` when any `targetYards < 0`.
5. `domain/model/Session.kt`:
   - `SessionSet`: add at the end `val targetIntervalSec: Int = 0`, `val targetYards: Int = 0`, `val intervalSec: Int? = null` (KDoc: swim plan / swim interval done, null = not logged).
   - `LoggedField`: add `INTERVAL` at the end.
   - `NextTarget`: add at the end `val intervalSec: Int? = null`, `val yards: Int? = null` (null leaves the stored value).
6. `ui/SetText.kt`: add `ExerciseKind.SWIM` branches:
   - `target`: `Swim.formatTarget(set.targetReps, set.targetYards, set.targetIntervalSec)`.
   - `did`: `"—"` if `reps == null && intervalSec == null`; else `"${reps ?: "—"} @ ${intervalSec?.let(Swim::formatInterval) ?: "—"}"`.
   - `sharedTargetLabel` already only adds " lb" for WEIGHTS; leave it.
   Update the KDocs.
7. Fix any other `when (kind)` over `ExerciseKind` that stops compiling (it must be exhaustive). If any exists outside the files above, treat SWIM like CARDIO there and mention it in your report.

## Tests (required)
- Create `app/src/test/java/dev/workout/domain/SwimTest.kt`:
  - `formatTarget(10, 100, 100)` == `"10 × 100 yd @ 1:40"`
  - `formatTarget(10, 0, 100)` == `"10 @ 1:40"`
  - `formatTarget(4, 50, 0)` == `"4 × 50 yd"`
  - `formatTarget(4, 0, 0)` == `"4"`
  - `formatInterval(100)` == `"1:40"`, `formatInterval(65)` == `"1:05"`
  - `normalizeYards(-25)` == 0, `normalizeYards(75)` == 75
  - `formatYardsWithUnit(100)` == `"100 yd"`
  - `Cardio.parseTime("1:40")` == 100 and `Cardio.formatTimeField(100)` == `"1:40"` (interval round-trip)
- `app/src/test/java/dev/workout/ui/SetTextTest.kt` (add cases, keep existing ones):
  - swim target for a set with targetReps 10, targetYards 100, targetIntervalSec 100 is `"10 × 100 yd @ 1:40"`
  - swim did with reps 9, intervalSec 105 is `"9 @ 1:45"`; with nothing logged is `"—"`; with reps 9 only is `"9 @ —"`
  - `sharedTargetLabel` for a swim exercise is `"Target: 10 × 100 yd @ 1:40"` (no " lb")
- A `RoutineDraft` problems test (add to an existing test file that tests `problems()`, or create `app/src/test/java/dev/workout/domain/RoutineDraftSwimTest.kt`): negative interval and negative yards each produce their message.

## Constraints
- No new dependencies. No database, entity, repository or UI screen changes in this task.
- New fields must have defaults so all existing callers still compile.
- Existing tests may change only where listed here: none.

## Done when
- Gate passes: the command is given in your prompt.
- Every item in Changes and Tests is done, and nothing beyond them.
