# Workout Tracker v0.2: Spec Addendum

As of 2026-11-28. Status: **requested by owner in chat** ("on the screen which lists all my workouts add a last completed", "an option for cardio exercises, which will just have time and distance").

This addendum extends `SPEC.md` (v0) and `SPEC-v0.1.md`. Where they conflict, this file wins, and only for the sections it names. Everything else still applies: architecture rules, sync readiness (UUIDs, `updatedAt`, soft deletes, injected `Clock`), Tech stack, the testing bar, and the review process.

It adds two milestones:

- **M7: Last completed.** Each routine card on the Routines screen says when that routine was last finished.
- **M8: Cardio exercises.** An exercise can be *weights* (sets × reps × weight, as today) or *cardio* (time and distance).

## Changes to SPEC.md → Scope

"Exercise types other than weights" moves from non-goals into scope, limited to one other type: **cardio**. Everything else in the non-goals lists stays.

## Changes to SPEC.md → Tech stack

None. No new dependencies.

---

## M7: Last completed

- [ ] Each routine card shows a "Last done" line under the exercise count
- [ ] The value is the latest `completedAt` of that routine's COMPLETED, non-deleted sessions. DISCARDED and IN_PROGRESS sessions don't count
- [ ] Labels, using the injected `Clock`'s zone and date: `Last done: today`, `Last done: yesterday`, `Last done: N days ago` (2 to 6 days), otherwise `Last done: <medium date>` (e.g. `Nov 12, 2026`). A routine with no completed session shows `Not done yet`
- [ ] Sessions are linked by `routineId`, so renaming a routine keeps its last-done date
- [ ] No schema change

`SessionRepository` gains `observeLastCompletedByRoutine(): Flow<Map<String, Instant>>` (routine id → latest `completedAt`).

### Required tests

- The repository returns the latest completion per routine and ignores discarded, in-progress and soft-deleted sessions
- The label function covers today, yesterday, N days ago, an older date and never, across a zone boundary
- Routines ViewModel (Turbine): finishing a session updates that routine's "Last done"

---

## M8: Cardio exercises

### Model

`ExerciseKind { WEIGHTS, CARDIO }`. A cardio exercise has a target **time** (whole seconds) and a target **distance** (miles, rounded to 0.01). It always has exactly one entry per session; sets, reps and weight don't apply to it.

### Data model

Schema version goes from 2 to 3, with a written migration and a migration test. No destructive fallback. Every new column is added with `ALTER TABLE ... ADD COLUMN` and a default, so existing rows become weights exercises with zero cardio values.

| Table | New column | Type |
| --- | --- | --- |
| `exercise` | `kind` | `TEXT NOT NULL DEFAULT 'WEIGHTS'` |
| `exercise` | `targetDurationSec` | `INTEGER NOT NULL DEFAULT 0` |
| `exercise` | `targetDistance` | `REAL NOT NULL DEFAULT 0` (miles) |
| `session_exercise` | `kind` | `TEXT NOT NULL DEFAULT 'WEIGHTS'`. Snapshot of the exercise kind when the session started |
| `session_set` | `targetDurationSec` | `INTEGER NOT NULL DEFAULT 0`. Copied when the set is created |
| `session_set` | `targetDistance` | `REAL NOT NULL DEFAULT 0`. Copied when the set is created |
| `session_set` | `durationSec` | `INTEGER`, null = not logged |
| `session_set` | `distance` | `REAL`, null = not logged |

A cardio session entry is one `session_set` row that uses the duration/distance columns. Its reps/weight columns stay null and its reps/weight targets are 0.

### Routine editor

- [ ] Each exercise has a **Weights / Cardio** choice. New exercises start as Weights
- [ ] Weights shows sets, reps and weight as today. Cardio shows **time** (minutes, ±1 min, typed as `30` or `30:15`) and **distance** (miles, ±0.1 mi)
- [ ] Switching an exercise to Cardio sets its target sets to 1. Its kind can be switched either way; past sessions keep their own snapshot kind
- [ ] Validation adds: time ≥ 0 and distance ≥ 0

### Session screen

- [ ] A cardio exercise shows one row: its target as text (e.g. `30:00 · 3 mi`, or just `30:00` when the distance target is 0), editable "did" time and distance fields with the target as a faint placeholder, and a checkbox
- [ ] Steppers on an empty field start from the target. Checking an empty entry fills it from the target; values already entered are kept
- [ ] Cardio exercises have no Add set or remove buttons

### Finish screen

- [ ] A cardio exercise shows `Did: 28:30 · 3.1 mi` (or `—`) and "Next time" time and distance, defaulting to the current targets. Save writes only changed targets, in the same transaction as today

### History

- [ ] The detail view shows a cardio entry as `28:30 · 3.1 mi (target 30:00 · 3 mi)`, `—` if not logged

### Required tests

- Migration 2 → 3: existing rows keep their data and get the default kind and zero cardio values
- Creating and updating a routine with a cardio exercise stores its kind and targets; switching kind changes only that row
- Starting a session creates one entry per cardio exercise with the target snapshot and null did-values
- Checking an empty cardio entry fills it from the target; checking a filled one keeps its values
- Finish writes changed cardio targets only
- Time parsing and formatting (`30`, `30:15`, invalid input) and distance rounding
- ViewModel tests (Turbine) for the cardio behaviour in the editor, Session and Finish

---

## M9: Done this week

Requested by owner in chat: "keep [the days-ago line], but we also have a checkmark box on the right that marks that it has been done this week with the week restarting on Sunday".

- [ ] Each routine card keeps its "Last done" line and gets a read-only checkmark box at its right edge
- [ ] The box is checked when the routine's latest completion falls in the current week. Weeks start on **Sunday** and are computed in the injected `Clock`'s zone
- [ ] It clears by itself when a new week starts (no stored state; it is derived from `observeLastCompletedByRoutine`)
- [ ] Tapping the box does nothing; it is a status indicator, not an input
- [ ] No schema change

### Required tests

- The week function: done earlier this week (including Sunday 00:00), done last Saturday night (not this week), never done, and a zone boundary
- Routines ViewModel (Turbine): finishing a session checks that routine's box and leaves the others unchecked

---

## Milestones (added)

8. **M7: Last completed.** Repository query, label function, Routines card, tests.
9. **M8: Cardio exercises.** Schema v3 with migration and migration test, editor/Session/Finish/History changes, tests.
10. **M9: Done this week.** Week function, checkmark on the Routines card, tests.
