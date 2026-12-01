## Summary
Adds a Pixel Watch (Wear OS) companion app. On the watch you pick a routine, step through the exercises one at a time, log sets, and on Finish review and adjust next time's targets. The phone stays the only source of truth: the watch is a remote for the phone's Room database over the Wear Data Layer, so there's one history and one set of targets.

## Changes
- New `:shared` Android library: `Weight`, `Cardio` (+ `ExerciseKind`) and `Swim` moved here (same package, no import changes), plus the watch protocol (`WatchState` DTOs, `WatchCommand`, `WearJson`, `WearPaths`).
- Phone: `buildWatchState` (incl. next-target suggestion from the last checked set), `WatchCommandHandler`, `WatchStatePublisher` + `DataLayerStateSink` (DataItem `/workout/state`), `PhoneWearListenerService` (messages on `/workout/command`, applied in order). Started from `App.onCreate`.
- New `:wear` app (applicationId `dev.workout`, not standalone): `DataLayerPhoneLink`; Home, Session, Set editor and Finish ViewModels and screens (Wear Compose Material), `SwipeDismissableNavHost` driven by the phone's session state; Resume chip when a workout is already running.
- Deps (approved in the plan): Wear Compose Material/Foundation/Navigation 1.7.2, play-services-wearable 20.0.1, kotlinx-coroutines-play-services. No `INTERNET` permission.
- `CLAUDE.md`: modules and watch architecture. Release script bumps the wear version too.

## Testing
- Gate: `./gradlew assembleDebug test` (via `_harness/bin/verify.sh`), all modules.
- New tests: `WearJsonTest`, `WatchStateMapperTest`, `WatchCommandHandlerTest` and `WatchStatePublisherTest` (Room in-memory), watch `HomeViewModelTest`, `SessionViewModelTest`, `SetEditorViewModelTest`, `FinishViewModelTest`, `WatchTextTest`, `FakePhoneLinkTest`. +81 test functions.
- Manual (Android Studio): install the phone and watch debug builds from the same machine (same debug key).

## Process
9 tasks, all by Qwen. Cycles: 01–08 one cycle each; 09 two cycles (Prev/Next clipped in round buttons; no way back into a running workout from Home). No splits.

🤖 Generated with [Claude Code](https://claude.com/claude-code)
