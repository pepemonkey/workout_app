# workout_app

A single-user, offline Android workout tracker in Kotlin, Compose and Room. Exercises are weights (sets × reps × lb), cardio (time, distance, incline) or swim (count × yards @ interval). You pick a routine, log sets, and save a dated session; the logged values become the targets for next time. The data layer is built so a home-server sync can be added later without migrating data. A Pixel Watch companion (`:wear`) lets you pick a routine, step through exercises, log sets and set next targets; it's a remote for the phone's database.

The shared workflow is in `../CLAUDE.md` and the `feature` skill. This file is the project reference for both Claude and Qwen. The code and its tests are the source of truth for current behaviour. Claude updates this file during planning when a feature changes the architecture, the stack or a rule here.

## Where things live
- `.claude/tasks/<slug>/`: each feature's plan (including its behaviour and acceptance criteria), numbered task files (what Qwen reads), reviews and run log.
- `PROGRESS.md`: history. Milestones M0 to M9 built v0; after that, there's one entry per shipped version.

## Commands
- Gate: `./gradlew assembleDebug test` (run through `_harness/bin/verify.sh`, which sets `JAVA_HOME`)
- `JAVA_HOME` must point to a JDK. `/opt/android-studio/jbr` works.
- Don't run `installDebug` or anything else that needs a device or emulator. Manual testing happens in Android Studio.

## Stack (versions in `gradle/libs.versions.toml`)
Kotlin only · Jetpack Compose + Material 3 (single activity, no Fragments or XML layouts) · type-safe Navigation Compose routes (kotlinx.serialization) · ViewModel + `StateFlow` · coroutines + Flow · Room with KSP · kotlinx.serialization JSON for the seed file · manual DI via `AppContainer` · tests with JUnit, kotlinx-coroutines-test, Turbine and Robolectric (Room in-memory).

Watch: Wear Compose Material/Foundation/Navigation · `play-services-wearable` + `kotlinx-coroutines-play-services` (Wear Data Layer; phone and watch).

Package `dev.workout` · minSdk 33 · targetSdk and compileSdk at the latest stable API · portrait only · edge-to-edge with correct insets · target device Pixel 11 Pro.

## Modules
- `:app`: the phone app (owns the Room database).
- `:shared`: Android library used by both apps: `Weight`, `Cardio` (+ `ExerciseKind`), `Swim` (package `dev.workout.domain.model`) and the watch protocol `dev.workout.wear.protocol` (DTOs, `WatchCommand`, `WearJson`, `WearPaths`).
- `:wear`: the Wear OS app. Same applicationId `dev.workout` as the phone (the Data Layer requires it). No database.

## Watch architecture
- The phone is the only source of truth. `WatchStatePublisher` (started in `App.onCreate`) publishes `WatchState` (routines + IN_PROGRESS session + suggested next targets) as the DataItem `/workout/state`.
- The watch sends `WatchCommand`s as messages on `/workout/command`; `PhoneWearListenerService` applies them in order through `WatchCommandHandler` and the repositories. The watch never writes data itself.
- Watch screens → ViewModels → `PhoneLink` (fake in tests, `DataLayerPhoneLink` for real). Wear Compose Material (not Material3) + `SwipeDismissableNavHost`.

## Architecture
Compose screens → ViewModels → repository interfaces (`domain/repository`) → Room implementations (`data/repository`). A future sync implementation goes behind the same interfaces.

```
dev.workout
├── App.kt, AppContainer.kt, MainActivity.kt
├── domain/model        plain Kotlin data classes
├── domain/repository   RoutineRepository, SessionRepository
├── data/local          entities, DAOs, AppDatabase, Migrations, mappers
├── data/repository     Room implementations
├── data/seed           SeedLoader + DTOs (reads assets/seed_routines.json once, on first launch)
└── ui/                 one package per screen, plus components/, navigation/, theme/
```

- Room entities stay in `data/local` and are mapped at the repository edge. They never reach the UI.
- Each ViewModel exposes one immutable `StateFlow<UiState>` and takes user actions as functions. No business logic in composables.
- Every change in the session flow is saved immediately, with no save button, so killing the app loses nothing.

## Data rules (sync-readiness)
- IDs are UUID strings generated on the device, never auto-increment.
- Every table has `id`, `createdAt`, `updatedAt` and a nullable `deletedAt`, all in epoch ms (UTC).
- Every write goes through a repository and sets `updatedAt`. Deletes are soft: they set `deletedAt`.
- Every normal query filters out rows where `deletedAt` is set.
- Time always comes from the injected `Clock`. Tests use a fake one.
- Sessions snapshot routine and exercise names, so history stays correct after a rename.
- At most one IN_PROGRESS session exists at a time, enforced in the repository.
- Weight is in pounds (`Double`, 0.5 lb steps). Rounding and formatting live only in `domain/model/Weight` (in `:shared`).
- Cardio and swim values are formatted only in `domain/model/Cardio` and `domain/model/Swim`. Swim yards are whole yards (`Int`, 25 yd steps); swim intervals are whole seconds (`Int`, 5 s steps). A swim count reuses `targetReps`/`reps`.
- Schema changes: bump the `AppDatabase` version, write a `Migration` in `Migrations.kt`, commit the exported schema in `app/schemas/`, and add a migration test.

## Tests
The data layer and ViewModels must have tests (ViewModels use Turbine). Compose UI tests are optional. Every feature adds tests for the behaviour it introduces.

## Never
- Add a dependency that isn't in the stack above, unless the feature plan explicitly approves it
- Add the `INTERNET` permission or any network code (the Wear Data Layer between phone and watch is allowed; it goes through Google Play services, not the network stack)
- Use destructive Room migrations or `fallbackToDestructiveMigration`
- Hard-delete user data
- Skip, `@Ignore`, delete or weaken a test to make the gate pass
- Write Java source files or XML layouts
