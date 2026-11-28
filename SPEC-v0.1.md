# Workout Tracker v0.1: Spec Addendum

As of 2026-11-28. Status: **approved by owner**

This addendum extends `SPEC.md` (v0). Where they conflict, this file wins, and only for the sections it names. Everything else in `SPEC.md` still applies: architecture rules, sync readiness (UUIDs, `updatedAt`, soft deletes, injected `Clock`), Tech stack, the testing bar, and the review process.

It adds two milestones:

- **M5: Separate logging from targets.** While you work out, you log what you actually did, with the target shown beside it for reference. Next time's targets are set on purpose on the Finish screen; they are no longer copied from what you logged.
- **M6: Routine editor.** Create, edit and delete routines and their exercises in the app.

## Changes to SPEC.md → Scope

These move from non-goals into scope:

- Creating, renaming and deleting routines in the app
- Adding, editing, removing and reordering a routine's exercises, including their targets

These are still non-goals: reordering routines on the start screen, exercise types other than weights, per-set targets inside a routine (there is still one target per exercise), and everything else in the v0 non-goals list.

## Changes to SPEC.md → Tech stack

None. No new dependencies. The migration test (M5) runs under Robolectric without `room-testing`: it builds a v1 database from `app/schemas/.../1.json`, runs the migration, and checks the data.

---

## M5: Separate logging from targets

### Data model

Schema version goes from 1 to 2, with a written migration and a migration test. There is no destructive fallback.

`session_set` changes:

| Column | v1 | v2 |
| --- | --- | --- |
| `targetReps` | n/a | `Int`, not null. The planned reps for this set, copied when the set is created |
| `targetWeight` | n/a | `Double`, not null. The planned weight for this set, copied when the set is created |
| `reps` | `Int` not null, prefilled with the target | `Int?`. What was actually done. `null` means not logged yet |
| `weight` | `Double` not null, prefilled with the target | `Double?`. What was actually done. `null` means not logged yet |

**Migration 1 → 2:** copy every existing row with `targetReps = reps` and `targetWeight = weight`, and keep `reps` and `weight` as they are. The v1 values were the prefilled targets, edited where you changed them, so this keeps history intact. Changing a column's nullability means rebuilding the table (create new, copy, drop, rename) and recreating its index on `sessionExerciseId`.

### Session screen (replaces the v0 criteria where they differ)

- [ ] Each set row shows the set number, the target as plain text (e.g. `8 × 135`), editable "did" reps and weight fields, and a checkbox
- [ ] When a session starts, each exercise gets `targetSets` rows with `targetReps` and `targetWeight` from the exercise, and **empty** did-fields
- [ ] Steppers on an empty field start from the set's target (reps ±1, weight ±5 lb)
- [ ] Checking a set whose did-fields are empty fills them with the set's target ("did as planned" in one tap). Checking a set never overwrites values you already entered
- [ ] Editing a set's did-weight carries the value down to the did-weight of later unchecked sets of that exercise
- [ ] "Add set" copies the last set's **target** and leaves the new set's did-fields empty. If every set was removed, it uses the exercise's current targets
- [ ] Removing a set, instant saving, Finish and Discard work as in v0

### Finish screen (replaces the v0 "Next time" defaults)

- [ ] Each exercise shows what you did as read-only text (e.g. `Did: 8 × 135, 7 × 135, —`), with `—` for a set that wasn't logged
- [ ] "Next time" sets, reps and weight **default to the exercise's current targets**; they are no longer derived from the logged sets
- [ ] Each "Next time" value can be edited (sets ≥ 1, reps ≥ 0, weight ≥ 0 in 0.5 lb steps)
- [ ] Save does it all in one transaction, as in v0. Only exercises whose targets actually changed are written (and get a new `updatedAt`)

### History

- [ ] "X of Y sets" counts checked sets, as before
- [ ] The detail view shows each set as `did reps × did weight` with its target next to it (e.g. `7 × 135 (target 8 × 135)`), `—` for a set that wasn't logged, and checked or not

### Required tests (added to SPEC.md → Testing)

- Migration 1 → 2: existing sets keep their reps and weight, `targetReps` and `targetWeight` equal the old values, and the session/exercise data is unchanged
- Starting a session creates sets with the target snapshot and `null` did-values
- Checking an empty set fills it from the target; checking a filled set keeps its values
- Add set copies the target and leaves did-values empty
- Finish defaults equal the current targets whatever was logged; only changed targets are written
- ViewModel tests (Turbine) for the new Session and Finish behaviour

The v0 test "Finish defaults: Next time is computed from the checked sets" is replaced by the Finish-defaults test above. This is an intentional change of requirement, not a weakened test.

---

## M6: Routine editor

### Navigation

- The Routines screen gets a **New routine** button and an **Edit** action on each routine card. Tapping the card still starts a workout.
- Both open the **Routine editor** screen, with a type-safe route: `RoutineEditorRoute(routineId: String?)`, where `null` means a new routine.

### Routine editor screen

- [ ] Fields: routine name, plus a list of exercises. Each exercise has a name and target sets, reps and weight (same steppers and limits as Finish)
- [ ] Add exercise (appended at the end), remove an exercise, and move an exercise up or down
- [ ] Edits are a local draft. **Save** validates and writes everything in one transaction. **Back** with unsaved changes asks whether to discard them
- [ ] Validation: the routine name isn't blank, there is at least one exercise, every exercise name isn't blank, sets ≥ 1, reps ≥ 0, weight ≥ 0 (rounded to 0.5 lb). Save is disabled, or shows the problem, until the draft is valid
- [ ] **Delete routine** (only for existing routines) asks for confirmation, then soft-deletes the routine and its exercises
- [ ] If the routine has an IN_PROGRESS session, the editor is read-only and says to finish or discard that workout first, and the routine can't be deleted

### Data rules

- [ ] An edited exercise keeps its id, so its history and targets stay linked. A removed exercise is soft-deleted, and a new one gets a new UUID
- [ ] Exercise `sortOrder` follows the editor's list order. A new routine's `sortOrder` is one more than the highest existing (including soft-deleted)
- [ ] Only rows that actually changed are written and get a new `updatedAt`
- [ ] Past sessions are unaffected: they keep their snapshot routine and exercise names
- [ ] Seeding still never runs again once any routine has existed, even if you delete them all

### Repository (added to `RoutineRepository`)

- `createRoutine(draft): Routine`
- `updateRoutine(id, draft): Routine`
- `deleteRoutine(id)`

`RoutineDraft(name, exercises: List<ExerciseDraft>)` and `ExerciseDraft(id: String?, name, targetSets, targetReps, targetWeight)` are domain models. All three methods throw if the routine has an IN_PROGRESS session.

### Required tests

- Create inserts the routine and its exercises in order, with UUIDs and timestamps
- Update renames, changes targets, reorders, adds and soft-deletes exercises; unchanged rows keep their `updatedAt`
- Delete soft-deletes the routine and its exercises, and they disappear from every normal query
- Edits and deletes are rejected while the routine has an IN_PROGRESS session
- Renaming a routine or exercise doesn't change past sessions in History
- Validation rejects each invalid draft case
- Routine editor ViewModel (Turbine): load existing, edit, add/remove/move exercises, save, discard-changes prompt, delete

---

## Milestones (added)

6. **M5: Separate logging from targets.** Schema v2 with migration and migration test, Session/Finish/History changes, tests.
7. **M6: Routine editor.** Repository methods, editor screen and navigation, tests.

Same process as v0: one milestone per run, the gate, a commit, and a spec-reviewer PASS before the next one.
