# wear-companion

- Type: feat · Branch: `feat/wear-companion` · Base: `b799c68` · Started: 2026-12-01
- Status: IMPLEMENTING

## Request
"A Pixel Watch app that goes along with the workout app. It should just allow you to select a workout, go through each exercise one by one, log, and set next workout's target."

Planning answers:
- Data: the **phone is the source of truth**. The watch is a remote for the phone's Room DB over the Wear Data Layer (Bluetooth, no internet). Approved new deps: Wear Compose, play-services-wearable (+ kotlinx-coroutines-play-services for `await()`).
- Next targets: **review & adjust** on the watch, prefilled from what was logged.
- An IN_PROGRESS session (from either device) is **resumed** on the watch; changes show on both.

## Behaviour
- Watch home: list of routines (name, exercise count). If a session is in progress, the watch goes straight to it.
- Tap a routine → the phone starts a session (same rules as the phone: one IN_PROGRESS at a time).
- Session screen shows one exercise at a time: name, "2/6", its target, and its sets. Each set row: tap the checkbox to check/uncheck (checking fills empty values from the target, as on the phone); tap the row to open the set editor. "Previous"/"Next" move between exercises; the last exercise shows "Finish". It opens on the first exercise that isn't done.
- Set editor: −/+ for the kind's fields (weights: reps ±1, weight ±5 lb; cardio: time ±1 min, distance ±0.1 mi, incline ±0.5 %; swim: count ±1, interval ±5 s). Every change is saved on the phone immediately. "Done" checks the set and goes back.
- Finish screen: each exercise's next target, prefilled from what was logged (fallback: current target), with −/+ per field; "Save" finishes the session on the phone and writes the targets; "Discard" (tap twice) discards it. Back returns to the session.
- If the phone can't be reached, the watch shows "Phone not reachable" instead of silently doing nothing.
- The phone app works exactly as before; anything done on the watch shows on the phone and vice versa.

## Approach
Three Gradle modules:
- `:shared` (Android library, `dev.workout.shared`): `Weight`, `Cardio` (+ `ExerciseKind`), `Swim` move here **with the same package** `dev.workout.domain.model` (no import changes), with their tests. New `dev.workout.wear.protocol`: serializable DTOs `WatchState`/`WatchRoutine`/`WatchSession`/`WatchSessionExercise`/`WatchSet`/`WatchNextTarget`, sealed `WatchCommand`, `WearPaths`, `WearJson`.
- `:app` (phone), new package `dev.workout.wear`:
  - `buildWatchState(routines, session)` maps domain → DTO and computes the suggested next target per exercise.
  - `WatchCommandHandler` applies a `WatchCommand` through the repositories (never throws).
  - `WatchStatePublisher` combines `observeRoutines()` + `observeInProgressSession()` and pushes JSON to a `WatchStateSink`; started in `App.onCreate`.
  - `DataLayerStateSink` (DataClient DataItem `/workout/state`, urgent) and `PhoneWearListenerService` (MessageClient `/workout/command`, handled in order with `runBlocking`).
- `:wear` (watch app, namespace `dev.workout.wear`, **applicationId `dev.workout`** — Data Layer requires the same id and signing key as the phone). No database. `PhoneLink` interface (`state: StateFlow<WatchState?>`, `send(cmd): Boolean`), real `DataLayerPhoneLink`. ViewModels `HomeViewModel`, `SessionViewModel`, `SetEditorViewModel`, `FinishViewModel` over `PhoneLink`. UI in Wear Compose Material (1.7.2) with `SwipeDismissableNavHost`.

Next-target suggestion (phone, `buildWatchState`), using the routine's current exercise and the session's sets:
- sets and yards always = current target.
- Weights: reps / weight = the last checked set's logged value if non-null, else current target.
- Cardio: time / distance / incline = the checked set's logged value if non-null, else current target.
- Swim: count (reps) / interval = the checked set's logged value if non-null, else current target.
- An exercise no longer in the routine gets `next = null` and is left off the Finish screen.

No schema change. No `INTERNET` permission (Data Layer goes through Google Play services on Bluetooth/the paired link). Version bump: minor → v0.4.0; `bump_version` in `.claude/harness.conf` now also bumps `wear/build.gradle.kts`.

## Out of scope
- Adding/removing sets, notes, history or the routine editor on the watch.
- A standalone watch mode (watch needs the phone reachable to change anything).
- Tiles, complications, ongoing activity, heart rate.
- Release signing setup.

## Acceptance criteria
- [ ] `:shared` exists; Weight/Cardio/Swim and their tests live there; `:app` builds and all existing tests pass.
- [ ] Every `WatchCommand` and `WatchState` round-trips through `WearJson` (tests).
- [ ] `buildWatchState` maps routines/session and computes next targets as above (tests per kind, unchecked fallback, missing exercise).
- [ ] `WatchCommandHandler` applies each command through the repositories; starting while in progress / unknown ids don't crash (Room in-memory tests).
- [ ] `WatchStatePublisher` publishes on start and after each change, not for unchanged state (test with fake sink).
- [ ] Phone manifest registers the listener service; no `INTERNET` permission anywhere.
- [ ] `:wear` builds with applicationId `dev.workout`, watch feature declared, not standalone.
- [ ] Watch ViewModels tested with a fake `PhoneLink` (Turbine): home list/start/unreachable, session index & navigation & toggle, set editor steps send absolute values, finish prefill/steps/save/discard confirm.
- [ ] Watch UI: home → session → set editor → finish flow wired; session appearing/disappearing drives navigation.

## Tasks
| # | Task | Depends on |
|---|------|-----------|
| 01 | `:shared` module; move Weight/Cardio/Swim | n/a |
| 02 | Wear protocol DTOs + JSON codec | 01 |
| 03 | Phone: `buildWatchState` + next-target suggestion | 02 |
| 04 | Phone: `WatchCommandHandler` | 02 |
| 05 | Phone: publisher, Data Layer sink, listener service, wiring | 03, 04 |
| 06 | `:wear` module skeleton + `PhoneLink` | 02 |
| 07 | Watch: Home + Session + SetEditor ViewModels | 06 |
| 08 | Watch: Finish ViewModel | 06 |
| 09 | Watch: UI screens + navigation | 07, 08 |

## CLAUDE.md changes
Modules section (`:app`, `:shared`, `:wear`), approved Wear deps in Stack, the watch architecture, and that the Wear Data Layer is not "network code" (no `INTERNET` permission still holds).
