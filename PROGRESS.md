# Progress

## M0: Project skeleton: done 2026-11-28
- Commits: 00eb03e
- Review rounds: 1; final verdict PASS
- Decisions:
  - compileSdk is 37.2 (`release(37) { minorApiLevel = 2 }`), because Compose BOM 2026.11.01 requires compileSdk 37.1 or later. targetSdk stays at 37.
  - Kotlin 2.4.21 (latest stable) with KSP 2.3.14; AGP 9.5.3 uses its built-in Kotlin support.
  - `room-ktx`, `kotlinx-coroutines-android`, `lifecycle-viewmodel-compose` and `lifecycle-runtime-compose` are counted as part of the listed Room / coroutines / ViewModel choices.
  - The template's sample tests were moved to `dev.workout`, not deleted.
  - Environment: the gate needs `JAVA_HOME` set to a JDK (Android Studio's `jbr` was used).
- Non-blocking reviewer notes:
  - Robolectric was added up front; M1 must actually use it for in-memory Room tests (or remove it).
  - `appContext` in AppContainer is unused until M1.
  - The placeholder screens have no navigation between them yet (M2 to M4 add it).
  - Commit the exported Room schema in M1.

## M1: Data layer: done 2026-11-28
- Commits: 26b2180
- Review rounds: 1; final verdict PASS
- Decisions:
  - The repository exposes the full session API, including `finishSession`, so the spec's data-layer tests (transactional finish, discard, history, soft delete, updatedAt) are in M1. The "Next time" defaults computation is left for M3.
  - Seeding counts every routine row, soft-deleted ones included, so it never re-seeds ("skipped if any routine already exists").
  - Removing a set soft-deletes it and renumbers the remaining sets of that exercise (each renumbered set's `updatedAt` is set).
  - `addSet` copies the last set; if every set was removed, it falls back to the exercise's current targets.
  - Weight carry-down applies to every later unchecked set of the same exercise, not only to the sets up to the next checked one.
  - Weights are rounded to the nearest 0.5 lb when stored. Rounding and formatting live in `domain/model/Weight`.
  - A session records `zoneId` from the injected Clock's zone (`Clock.systemDefaultZone()` in the app).
  - Only an IN_PROGRESS session can be edited, discarded or finished; writes to other sessions are rejected.
  - Room tests use Robolectric (SDK 36, plain `Application`) with an in-memory database.
- Non-blocking reviewer notes:
  - `finishSession` overwrites notes with whatever it is passed; M3 must pass the current notes through.
  - `finishSession` doesn't check that a NextTarget's exercise belongs to the session's routine.
  - `Clock.systemDefaultZone()` fixes the zone when the process starts.
  - Seeding is asynchronous, so Routines may be empty for a moment on first launch.
  - The "Finish defaults" test belongs to M3.

## M2: Routines and Session screens: done 2026-11-28
- Commits: c633f2d
- Review rounds: 1; final verdict PASS
- Decisions:
  - Set edits are written as each keystroke parses (reps and weight), so killing the app loses nothing. Writes run one at a time, in order, on the application scope, so leaving the screen can't cancel one.
  - Stepper taps read the stored set before writing, so quick repeated taps add up.
  - The "resume or discard" dialog offers "Resume" (open the existing session) or "Discard and start new". Dismissing it changes nothing.
  - Removing a set needs no confirmation (it's a soft delete).
  - The Session screen returns to Routines if its session is no longer IN_PROGRESS.
  - No icon dependency: text glyphs are used for −, +, ✕ and ✓.
- Non-blocking reviewer notes:
  - Discard-and-start runs as two repository transactions; an unexpected start failure would leave no session in progress.
  - Weight saves every partial keystroke and carries it down; the final value is correct, but committing on Done or focus loss would be smoother.
  - Make sure finishing (M3) doesn't make the Session entry on the back stack fire a second pop.
  - `write()` silently drops IllegalArgument/IllegalState failures.
  - `imePadding` may add extra space above the keyboard; check on the device.

## M3: Finish flow: done 2026-11-28
- Commits: f3d4984
- Review rounds: 1; final verdict PASS
- Decisions:
  - "Next time" defaults are a pure domain function (`defaultNextTarget`). "Last checked set" means the checked set with the highest set number.
  - "Next time" edits stay in the ViewModel until Save. Going back, or process death on Finish, recomputes them from the current sets. Notes are saved to the session as they're typed, so Back keeps them.
  - The Finish screen keeps "Next time" sets at 1 or more, so the next session never starts empty. The repository accepts 0 or more.
  - Exercises soft-deleted from the routine after the session started are left out of Finish, since they have no targets to write.
  - `finishSession` now rejects targets for exercises outside the session's routine (from the M1 review).
  - Save returns to Routines and removes both Finish and Session from the back stack.
  - The screen entry composables were renamed to `*Destination` so they don't clash with the route classes.
- Non-blocking reviewer notes:
  - `onSave` catches only IllegalState/IllegalArgument; an unexpected SQLite error would crash the app (the transaction still rolls back).
  - An unknown session id on Save shows the error message instead of returning to Routines (a narrow race).
  - The steppers stay enabled while saving; edits made during a save are ignored.

## M4: History: done 2026-11-28
- Commits: e1cc3d0
- Review rounds: 1; final verdict PASS
- Decisions:
  - A session's History date is its `completedAt` (falling back to `startedAt`), shown in the session's own `zoneId`. The list orders by `completedAt` DESC.
  - The detail view shows only COMPLETED sessions; any other status, or an unknown id, gets a "not available" message.
  - Removed (soft-deleted) sets are left out of the detail view and the "X of Y sets" counts.
  - The M0 placeholder screen was removed now that every route has a real screen.
- Non-blocking reviewer notes:
  - The detail top bar title is empty in the "not available" state.
  - The zone test could also cover two sessions in different zones.
  - `HistoryItem.date` is only used by tests.
  - The template's instrumented test is still present (not part of the gate).

## M5: Separate logging from targets: done 2026-11-28
Spec: SPEC-v0.1.md (owner-approved addendum, commit 3d8262f).
- Commits: 99e8d87
- Review rounds: 1; final verdict PASS
- Decisions:
  - Schema v2: `session_set` gains `targetReps`/`targetWeight`, and `reps`/`weight` become nullable. The migration rebuilds the table. The migration test builds a real v1 database from `1.json` under Robolectric (no `room-testing`).
  - Empty did-fields show the target as a faint placeholder.
  - A half-logged set shows `—` for the missing part (e.g. `— × 140`).
  - The v0 "Finish defaults from checked sets" logic and its test were removed; the addendum replaces that requirement.
- Non-blocking reviewer notes:
  - The migration test could also check the routine and session_exercise rows and the session timestamps and zone.
  - `finishSession` accepts sets ≥ 0; only the Finish screen enforces ≥ 1.
  - Weight carry-down can leave a set with a weight but no reps (`— × 140`).
  - A did-field can't be cleared back to "not logged" once set.

## M6: Routine editor: done 2026-11-28
Spec: SPEC-v0.1.md (owner-approved addendum).
- Commits: a7140ae
- Review rounds: 1; final verdict PASS
- Decisions:
  - A new exercise in the editor starts at 3 sets × 10 reps × 0 lb with a blank name; Save stays disabled until it has a name.
  - Routine and exercise names are trimmed on save.
  - Undoing an edit back to the loaded value clears the "unsaved changes" state.
  - When the routine list is empty, Routines shows "No routines yet" with the New routine button.
  - The editor's in-progress lock is checked when it opens; the repository enforces it again on Save and Delete.
- Non-blocking reviewer notes:
  - The editor's Save and Delete catch only RoutineInUse and IllegalArgument exceptions; any other error would crash and leave "Saving…" on screen.
  - The editor draft lives only in the ViewModel, so it is lost on process death.
  - Only the first validation problem is shown at a time.
  - No test covers a NaN weight.
  - Check on the device that tapping "Edit" doesn't also trigger the card's ripple.

## M7: Last completed: done 2026-11-28
Spec: SPEC-v0.2.md (owner request in chat, 2026-11-28).
- Commits: 2d96a67
- Review rounds: 1; final verdict PASS
- Decisions:
  - "Last done" compares calendar dates in the injected Clock's zone (the device's), not each session's own zone.
  - The label is computed in the ViewModel whenever the routines, sessions or in-progress state change.
- Non-blocking reviewer notes:
  - If the Routines screen stays open past midnight, "today"/"yesterday" go stale until something else updates.
  - The older-date label test builds its expected value with `Formatters.date` (locale-dependent) instead of a literal.
  - The query test's discarded/in-progress cases are also excluded by `completedAt IS NOT NULL`, so they don't pin the status filter.
  - Soft-deleted routines still appear in the last-completed map (harmless; the ViewModel only looks up live routines).

## M8: Cardio exercises: done 2026-11-28
Spec: SPEC-v0.2.md (owner request in chat, 2026-11-28; written by the agent and not yet separately approved).
- Commits: 2329ebc, f3dc6d7
- Review rounds: 2; final verdict PASS
- Decisions:
  - Two kinds: `WEIGHTS` (unchanged) and `CARDIO`. A cardio exercise is always exactly one session entry (one `session_set` row using the new duration/distance columns), with no Add set or remove.
  - Schema v3 uses additive `ALTER TABLE ADD COLUMN` with defaults; existing rows become weights exercises. The migration test builds a real v2 database from `2.json`.
  - Time is stored in whole seconds. It's typed as `30` (minutes), `30:15` or `1:05:00`; parts after the first must be two digits. The field shows `30` for whole minutes, so saving as you type never rewrites the text. Steppers move ±1 min.
  - Distance is in miles, rounded to 0.01, with ±0.1 mi steppers. A zero distance target is hidden in target text (`30:00`).
  - Switching an exercise to Cardio sets its target sets to 1; its reps and weight are kept, so switching back restores them (with 1 set).
  - In History's "X of Y sets", a cardio entry counts as one set. A half-logged entry shows `—` for the missing part (`28:30 · — mi`).
  - `NextTarget` gained optional `durationSec`/`distance`; null leaves the stored cardio target unchanged.
- Non-blocking reviewer notes:
  - `createRoutine`/`updateRoutine` rely on draft validation for non-negative time (the seed path clamps it).
  - Reps/weight writes aren't rejected on a cardio entry (or time/distance on a weights set); the UI never does this.
  - Typing `1:05:00` saves 65 min, and the field then shows `65`.
  - The Session time placeholder shows `30` while the target text beside it shows `30:00`.

## M9: Done this week: done 2026-11-28
Spec: SPEC-v0.2.md → M9 (owner request in chat, 2026-11-28; written by the agent and not yet separately approved).
- Commits: 5c23ab7, 2c61c2b
- Review rounds: 2; final verdict PASS
- Decisions:
  - The checkmark is a read-only status box at the card's right edge, after Edit. It is checked when the routine's latest completion falls between this week's Sunday and today, by calendar date in the injected Clock's zone.
  - A completion dated after today (e.g. after a clock change) doesn't count as this week.
  - Nothing is stored; the box is re-derived whenever the Routines state recomputes.
  - Taps on the box are swallowed by a 48dp area around it so they don't reach the card and start a workout.
- Non-blocking reviewer notes:
  - If the Routines screen stays open from Saturday night into Sunday, the box stays checked until the screen updates or is reopened (same as the M7 label).
  - The card's ripple may flash briefly when the box is tapped; check on the device.

## Fixes after M9: 2026-11-28 (owner request in chat)
- Back navigation slides instead of the library's default predictive-back shrink (dae529e).
- A logged ("did") field can be emptied back to "not logged". Only that set changes; nothing is carried down and the checkbox is kept.
- Finish Save and the editor's Save/Delete show an error instead of crashing on an unexpected failure (e.g. a disk error). Each is one transaction, so nothing is half-written, and Save can be retried.

## Fixes from an external code review: 2026-11-28 (owner request in chat)
- Clearing a set's did-weight now carries down to later unchecked sets, like any weight edit. Before, backspacing "135" to empty saved 13 and then 1 onto the later sets and left them there. This replaces the earlier "nothing is carried down when clearing" rule.
- The app clock reads the device's current zone on each call, so a session started after travelling records the right zone (`Clock.systemDefaultZone()` kept the zone from launch).
- The routine editor draft and the Finish screen's "Next time" values are kept in `SavedStateHandle`, so they survive the process being killed in the background.
- The repository rejects a "Next time" of 0 sets, matching the UI's minimum of 1.
- Session, Finish and editor lists no longer double-count the bottom bar above the keyboard (`consumeWindowInsets`).
- Dark mode gets a dark window theme (`values-night`), so there's no white flash on launch.
- The ✕/↑/↓ buttons have screen-reader labels; Session's action callbacks are remembered so cards can skip recomposition; unused imports removed.
- Not changed, on purpose: portrait lock and the read-only checkbox (both in the spec), new dependencies (room-testing, splash screen, Hilt, icons), sealed-model refactor, string resources, and a debug applicationId suffix (it would move your debug-build data to a new app).

## Cardio incline and shared set targets: 2026-11-28 (owner request in chat)
Request: "for cardio add incline, not just minutes and distance" and "if i have 3 sets of 15, it repeats that on each set row, when it only needs to show up once".
- Decisions:
  - Incline is a percent, rounded to 0.5 and at least 0, with ±0.5 steppers. It works like distance: a target on the exercise (editor and Finish "Next time"), copied to the entry when a session starts, and an optional "did" value that checking an empty entry fills from the target.
  - Schema v4 adds `exercise.targetIncline`, `session_set.targetIncline` (REAL NOT NULL DEFAULT 0) and `session_set.incline` (REAL, null = not logged) with plain ADD COLUMN, so existing data gets a zero target and no logged incline. Migration test builds a real v3 database from `3.json`.
  - Target and History text leave out a zero incline (`30:00 · 3 mi`); otherwise `30:00 · 3 mi · 12% incline`.
  - The Session screen's cardio entry is now a target line with the checkbox, then one labeled row each for time, distance and incline. Three steppers didn't fit side by side on the phone.
  - When every set of a weights exercise has the same target, the Session screen shows "Target: 15 × 135 lb" once under the exercise name and the rows show only the set number. History detail does the same and lists only what was done per set. If any set's target differs, each row shows its own target, as before.

## v0.1.0 Swim exercises: 2026-12-01
- New Swim kind: count × yards per rep @ interval (e.g. `10 × 100 yd @ 1:40`), logged as one entry with a did count and did interval. Each swim block is its own exercise.
- Schema v5 adds the swim columns with plain ADD COLUMN; existing data gets zero swim values.
- Editor, Session, Finish and History all handle swim.

## v0.4.0 Pixel Watch companion: 2026-12-01
- New `:wear` app: pick a routine, go through exercises one by one, log sets, review/adjust next targets, Save or Discard. Resumes a workout already in progress.
- The phone stays the source of truth; the watch talks to it over the Wear Data Layer (no internet). New `:shared` module holds Weight/Cardio/Swim and the protocol.
