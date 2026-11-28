# Workout Tracker v0 — Implementation Spec

As of 2026-11-28

## Overview

v0 is a single-user, offline Android app (Pixel 11 Pro) for logging a workout. You pick a routine, check off sets, save a dated session, and the logged values become the targets for next time. Everything stays on the phone. The data layer is built so a home-server sync can be added later without migrating data.

**Instructions for the implementing agent (Claude Code):**

1. Read this whole spec before writing code.
2. Build one milestone at a time (see Milestones). After each one, the spec-reviewer subagent reviews it; fix every blocking issue before moving on.
3. Use only the libraries in Tech stack. Do not add any other dependency.
4. If the spec is unclear, follow CLAUDE.md. Do not add features that aren't listed in Scope.
5. Keep each milestone in its own commit, with a message that names the milestone.

**Review:** after each milestone, the spec-reviewer subagent reviews the diff against this spec. It looks for spec violations, data-model or sync problems, and missing tests.

## Scope and non-goals

v0 covers one complete loop: pick a routine, log it, and see it in history.

**In scope:**

- Two routines (Push, Legs), loaded from a bundled seed file on first launch
- Start a session from a routine, prefilled with each exercise's current targets
- Per-set logging: check off each set and edit its reps and weight; add or remove sets during a session
- Finish a session: it is saved with a date, and the logged values become the next session's targets (editable before saving)
- Discard an in-progress session
- Resume an in-progress session after the app is closed or killed
- History list of completed sessions, newest first, with a detail view

**Non-goals (do not build):**

- Watch app, Health Connect, or any wearable integration
- Sync, backend, accounts, sign-in, or network permissions
- Creating or editing routines and exercises in the app (the seed file is edited instead)
- Cardio or any non-weight exercise type
- Charts, progress analytics, personal records
- Rest timers, notifications, widgets
- Unit switching (pounds only), settings screen, themes beyond Material 3 default with dynamic color

## Tech stack

Use the latest stable versions at project creation, managed through the Gradle version catalog (`gradle/libs.versions.toml`).

| Area | Choice | Notes |
| --- | --- | --- |
| Language | Kotlin | No Java source files |
| UI | Jetpack Compose + Material 3 | Single activity, no Fragments, no XML layouts |
| Navigation | Navigation Compose, type-safe routes | Kotlin serialization route classes |
| State | ViewModel + `StateFlow` | One immutable UI state data class per screen |
| Async | Kotlin coroutines + Flow | No RxJava, no LiveData |
| Storage | Room, compiled with KSP | Schema export on; no destructive migration fallback |
| Seed data | kotlinx.serialization JSON | Read from `assets/seed_routines.json` |
| DI | Manual `AppContainer` in the `Application` class | No Hilt or Koin in v0 |
| Tests | JUnit, kotlinx-coroutines-test, Turbine, Room in-memory DB | Robolectric only if needed for Room tests on the JVM |
| Build | Gradle Kotlin DSL | Must build with `./gradlew assembleDebug` and `./gradlew test` from the command line |

**Project settings:** package `dev.workout` (namespace and applicationId), minSdk 33, targetSdk and compileSdk at the latest stable API. No `INTERNET` permission in the manifest.

**Target device:** Pixel 11 Pro, the only device v0 must run on. Use edge-to-edge layout with correct insets. Tablets, foldables and landscape aren't supported; lock the app to portrait.

## Architecture

The UI never touches Room directly; it goes through repository interfaces. That boundary is what makes sync a later addition instead of a rewrite.

Layers, top to bottom: Compose screens → ViewModels → repository interfaces (`RoutineRepository`, `SessionRepository`) → Room repositories (v0). A home-server sync implementation is added later behind the same interfaces. The seed loader writes into Room on first launch.

**Rules:**

- **Domain models** are plain Kotlin data classes in `domain/model`. Room entities stay in `data/local` and are mapped at the repository edge. Entities never reach the UI.
- **Repository interfaces** live in `domain/repository`: `RoutineRepository`, `SessionRepository`. v0 has one implementation of each, backed by Room.
- **Every write goes through a repository** and sets `updatedAt`. Deletes are soft (set `deletedAt`). This is the change-tracking a future sync will read.
- **IDs are UUID strings generated on the device**, never auto-increment, so records created offline can't collide with server records later.
- **Time** comes from an injected `Clock` (`kotlinx.datetime` or `java.time`), so tests can control it. Store instants as UTC epoch milliseconds.
- **ViewModels** expose one `StateFlow<UiState>` and take user actions as functions. No business logic in composables.
- **Seeding** runs once, on first launch, in a single transaction. It's skipped if any routine already exists.

**Package layout:**

```
dev.workout
├── App.kt, AppContainer.kt, MainActivity.kt
├── domain/model        Routine, Exercise, Session, SessionExercise, SessionSet
├── domain/repository   RoutineRepository, SessionRepository
├── data/local          entities, DAOs, AppDatabase, mappers
├── data/repository     RoomRoutineRepository, RoomSessionRepository
├── data/seed           SeedLoader, seed DTOs
└── ui/                 routines/, session/, finish/, history/, navigation/, theme/
```

## Data model

Five Room tables. Targets live on the exercise; what was actually done lives on the session's sets. Sessions copy the routine and exercise names, so history stays correct if those are renamed later.

**Columns on every table:** `id` (UUID string, primary key), `createdAt`, `updatedAt` (epoch ms), `deletedAt` (epoch ms, nullable). Every query filters `deletedAt IS NULL` unless it's for sync or tests.

| Table | Columns (besides the shared ones) | Notes |
| --- | --- | --- |
| `routine` | `name`, `sortOrder` | Seeded: Push, Legs |
| `exercise` | `routineId` (FK), `name`, `sortOrder`, `targetSets`, `targetReps`, `targetWeight` | One target for every set. Index on `routineId` |
| `session` | `routineId` (FK), `routineName` (snapshot), `status` (IN_PROGRESS, COMPLETED, DISCARDED), `startedAt`, `completedAt` (nullable), `zoneId`, `notes` (nullable) | At most one IN_PROGRESS session at a time, enforced in the repository. `zoneId` lets the session date show in the zone where it happened |
| `session_exercise` | `sessionId` (FK), `exerciseId` (FK), `exerciseName` (snapshot), `sortOrder` | Created when the session starts. Index on `sessionId` |
| `session_set` | `sessionExerciseId` (FK), `setNumber`, `reps`, `weight`, `completed` | When the session starts, `targetSets` rows are created, each prefilled with `targetReps` and `targetWeight`. Index on `sessionExerciseId` |

**Units:** weight in pounds (`Double`, 0.5 lb steps). Pounds only in v0; keep formatting in one place.

**Migrations:** Room schema version starts at 1, with schemas exported to `app/schemas/`. Any later change needs a written migration and a migration test.

**Seed file** (`app/src/main/assets/seed_routines.json`). Use this file as written. The exercises are generic defaults for v0 and will change in v1.

```json
{
  "routines": [
    {
      "name": "Push",
      "exercises": [
        { "name": "Bench press", "sets": 3, "reps": 8, "weight": 135 },
        { "name": "Overhead press", "sets": 3, "reps": 8, "weight": 85 },
        { "name": "Incline dumbbell press", "sets": 3, "reps": 10, "weight": 50 },
        { "name": "Lateral raise", "sets": 3, "reps": 12, "weight": 15 },
        { "name": "Triceps pushdown", "sets": 3, "reps": 12, "weight": 50 }
      ]
    },
    {
      "name": "Legs",
      "exercises": [
        { "name": "Squat", "sets": 3, "reps": 5, "weight": 185 },
        { "name": "Romanian deadlift", "sets": 3, "reps": 8, "weight": 135 },
        { "name": "Leg press", "sets": 3, "reps": 10, "weight": 270 },
        { "name": "Leg curl", "sets": 3, "reps": 12, "weight": 80 },
        { "name": "Calf raise", "sets": 3, "reps": 15, "weight": 135 }
      ]
    }
  ]
}
```

## Screens and acceptance criteria

Four screens: Routines, Session, Finish, and History (list + detail). Each criterion below should be checkable by hand on the phone or by a test.

### 1. Routines (start screen)

Shows the two routines and a History button. If a session is in progress, a "Resume" card sits at the top.

- [ ] Routines appear in `sortOrder`, each showing its name and exercise count
- [ ] Tapping a routine starts a new session and opens the Session screen
- [ ] If a session is already in progress, tapping a routine asks: resume it, or discard it and start the new one
- [ ] The Resume card shows the routine name and start time, and opens that session

### 2. Session

One card per exercise, in order. Each card lists its sets as rows: set number, reps, weight, and a checkbox.

- [ ] Each exercise starts with `targetSets` set rows, prefilled with its target reps and weight
- [ ] Reps and weight are editable per set; numeric keyboard, with +/– steppers (reps ±1, weight ±5 lb)
- [ ] Editing a set's weight carries the new value down to the later unchecked sets of that exercise
- [ ] "Add set" copies the last set's values; a set can be removed (soft delete)
- [ ] An exercise shows as done when all its sets are checked
- [ ] Every change is saved to the database right away (no save button), so killing the app loses nothing
- [ ] "Finish" opens the Finish screen; it works even if not every set is checked
- [ ] "Discard" asks for confirmation, then marks the session DISCARDED and returns to Routines

### 3. Finish

A review step before saving. Lists each exercise with "Next time" sets, reps, and weight.

- [ ] "Next time" defaults: sets = number of checked sets; reps and weight = the last checked set's values. An exercise with no checked sets keeps its current targets
- [ ] Each "Next time" value can be edited here
- [ ] Optional notes field for the session
- [ ] "Save" does all of this in one transaction: sets status COMPLETED and `completedAt`, and writes the "Next time" values to the exercise targets
- [ ] Back returns to the Session screen with nothing lost

### 4. History

- [ ] List of COMPLETED sessions, newest first: date, routine name, sets completed (e.g. "14 of 15 sets")
- [ ] Dates show in the session's own `zoneId`
- [ ] Tapping a session opens a read-only detail view: each exercise with its sets (reps × weight, checked or not), plus notes
- [ ] Empty state when there are no sessions yet

## Testing

The data layer and ViewModels need tests; Compose UI tests are optional in v0. `./gradlew test` must pass before every milestone is handed in.

**Required tests:**

- Seeding: first run inserts every routine and exercise from the JSON; a second run inserts nothing
- Starting a session copies names into `session_exercise` and creates `targetSets` set rows with the target reps and weight
- Only one IN_PROGRESS session can exist; starting another without discarding fails
- Finish defaults: "Next time" is computed from the checked sets as specified, and unchecked exercises keep their targets
- Finishing writes "Next time" values to the exercise targets and marks the session COMPLETED, all in one transaction
- Discarding leaves targets unchanged and hides the session from History
- Soft-deleted rows (including removed sets) don't appear in any normal query
- Every write updates `updatedAt` (use a fake `Clock`)
- History is ordered newest first and shows only COMPLETED sessions
- ViewModels: Session and Finish screen state for the main actions (edit set, check off, add/remove set, finish, discard), tested with Turbine

## Milestones

Five milestones, each ending in a commit and a review before the next one starts.

1. **M0: Project skeleton.** The repo already contains the Android Studio "Empty Activity" template with package `com.example.workoutapp` and minSdk 36. Rename the namespace, applicationId and source package to `dev.workout`, set minSdk 33, lock portrait, and add the Tech stack dependencies to the version catalog. Add `AppContainer`, theme, and navigation with placeholder screens. Must build from the command line.
2. **M1: Data layer.** Entities, DAOs, database, mappers, repositories, seed loader, and all data-layer tests. No UI changes.
3. **M2: Routines and Session screens.** Start, edit, check off, add/remove sets, discard, resume, with instant saving.
4. **M3: Finish flow.** Finish screen, transactional save, targets update, ViewModel tests.
5. **M4: History.** List, detail, empty state.
