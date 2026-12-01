# Task 02: Schema v5, entities, mappers, routine repository

Feature: `swim-exercises`. This task is one part of `.claude/tasks/swim-exercises/plan.md`. Build only this part.

## Goal
Store swim targets and logged intervals in Room (schema v5 with a migration), map them to the domain, and make the routine repository save and load swim exercises.

## Context
Task 01 added `ExerciseKind.SWIM`, the `Swim` object (`domain/model/Swim.kt`), and these domain fields: `Exercise/NewExercise/ExerciseDraft.targetIntervalSec`, `.targetYards`; `SessionSet.targetIntervalSec`, `.targetYards`, `.intervalSec`.

Read first, and follow exactly how v3→v4 (cardio incline) was done:
- `data/local/Entities.kt`, `data/local/Mappers.kt`, `data/local/Migrations.kt`, `data/local/AppDatabase.kt` (version = 4)
- `app/schemas/dev.workout.data.local.AppDatabase/4.json` (Room exports `5.json` on build)
- `data/repository/RoomRoutineRepository.kt` (three places copy `targetIncline`: lines ~67, ~128, ~172; `targetSetsFor`)
- Tests: `app/src/test/java/dev/workout/data/MigrationTest.kt` (`migrate3To4KeepsCardioDataAndAddsZeroIncline`, `createDatabase`), `app/src/test/java/dev/workout/data/RoutineRepositoryTest.kt`, `CardioRepositoryTest.kt`

## Changes
1. `data/local/Entities.kt`:
   - `ExerciseEntity`: after `targetIncline` add `@ColumnInfo(defaultValue = "0") val targetIntervalSec: Int = 0` and `@ColumnInfo(defaultValue = "0") val targetYards: Int = 0` (KDoc "(schema v5)"). Update the `kind` comment to "WEIGHTS, CARDIO or SWIM".
   - `SessionSetEntity`: after `incline` add `@ColumnInfo(defaultValue = "0") val targetIntervalSec: Int = 0`, `@ColumnInfo(defaultValue = "0") val targetYards: Int = 0`, `val intervalSec: Int? = null` (KDoc: swim plan / swim interval done, null = not logged; schema v5).
2. `data/local/AppDatabase.kt`: `version = 5`.
3. `data/local/Migrations.kt`: add `MIGRATION_4_5` with a KDoc like `MIGRATION_3_4`:
   ```
   ALTER TABLE `exercise` ADD COLUMN `targetIntervalSec` INTEGER NOT NULL DEFAULT 0
   ALTER TABLE `exercise` ADD COLUMN `targetYards` INTEGER NOT NULL DEFAULT 0
   ALTER TABLE `session_set` ADD COLUMN `targetIntervalSec` INTEGER NOT NULL DEFAULT 0
   ALTER TABLE `session_set` ADD COLUMN `targetYards` INTEGER NOT NULL DEFAULT 0
   ALTER TABLE `session_set` ADD COLUMN `intervalSec` INTEGER
   ```
   Append it to `ALL_MIGRATIONS`.
4. Build so Room exports `app/schemas/dev.workout.data.local.AppDatabase/5.json`. It must exist and include the new columns. Do not edit `1.json`–`4.json`.
5. `data/local/Mappers.kt`: map the new fields both in `ExerciseEntity.toDomain()` and `SessionSetEntity.toDomain()`.
6. `data/repository/RoomRoutineRepository.kt`:
   - Every place that builds or copies an `ExerciseEntity` from a draft/new exercise (the three spots that set `targetIncline`) also sets `targetIntervalSec = <src>.targetIntervalSec.coerceAtLeast(0)` and `targetYards = Swim.normalizeYards(<src>.targetYards)`.
   - `targetSetsFor`: return 1 for `CARDIO` **or** `SWIM`; update its KDoc.

## Tests (required)
- `app/src/test/java/dev/workout/data/MigrationTest.kt`: add `migrate4To5KeepsDataAndAddsZeroSwimValues`, modelled on `migrate3To4...`: create a real v4 DB with `createDatabase(4)` containing a routine, a cardio exercise (with incline), a session, session_exercise and a session_set with logged values; open with `ALL_MIGRATIONS`; assert the old values are intact, `exercise.targetIntervalSec == 0`, `targetYards == 0`, `session_set.targetIntervalSec == 0`, `targetYards == 0`, `intervalSec` is null. Existing migration tests must still pass.
- Create `app/src/test/java/dev/workout/data/SwimRepositoryTest.kt` (use the same base class / setup as `CardioRepositoryTest.kt`):
  - `createRoutineSavesSwimTargets`: create a routine with a SWIM `ExerciseDraft` (targetSets 3, targetReps 10, targetYards 100, targetIntervalSec 100) → loaded exercise has kind SWIM, targetSets 1, targetReps 10, targetYards 100, targetIntervalSec 100.
  - `updateRoutineChangesSwimTargets`: update the same exercise to yards 50, interval 60 → loaded values updated and `updatedAt` set from the clock.
  - `negativeYardsAreRejected`: a draft with targetYards -25 fails `problems()` so createRoutine throws `IllegalArgumentException`.

## Constraints
- No destructive migration, no `fallbackToDestructiveMigration`. Plain ADD COLUMN only.
- Don't touch `RoomSessionRepository` yet (task 03), except where a compile error forces it; if so, report it.
- Existing tests may change only where listed here: none (only additions to `MigrationTest.kt`).

## Done when
- Gate passes: the command is given in your prompt.
- Every item in Changes and Tests is done, and nothing beyond them.
