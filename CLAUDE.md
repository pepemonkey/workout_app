# workout_app

An offline Android workout tracker in Kotlin, Compose and Room. The shared workflow is in `../CLAUDE.md` and the `feature` skill. This file holds the project facts and rules that both Claude and Qwen follow.

## Sources of truth
- `SPEC.md`: the current product spec, covering the data model, screens, acceptance criteria and tech stack. When a feature changes specified behaviour, Claude updates `SPEC.md` during planning. Qwen never edits it.
- `SPEC-v0.1.md` and `SPEC-v0.2.md`: historical. Don't edit them.
- `PROGRESS.md`: history. Milestones M0 to M9 built v0. After that, there's one entry per shipped version.
- `.claude/tasks/<slug>/`: each feature's plan, numbered task files (what Qwen reads), reviews and run log.

## Commands
- Gate: `./gradlew assembleDebug test` (run through `_harness/bin/verify.sh`, which sets `JAVA_HOME`)
- `JAVA_HOME` must point to a JDK. `/opt/android-studio/jbr` works.
- Don't run `installDebug` or anything else that needs a device or emulator. Manual testing happens in Android Studio.

## Architecture (details in SPEC.md → Architecture)
- Package `dev.workout`, single activity, Compose, type-safe Navigation Compose routes.
- One immutable UI-state data class per screen, exposed as `StateFlow` from a ViewModel.
- Manual DI through `AppContainer` in the `Application` class.
- Room (KSP) behind a repository. Entities never leak past the repository layer.
- Time always comes from the injected `Clock`.
- Data rules: UUID ids; every row has `createdAt` / `updatedAt` / `deletedAt`; every write sets `updatedAt`; deletes are soft deletes; every query filters out soft-deleted rows.
- Tests: JUnit, coroutines-test and Turbine. Room tests use an in-memory DB on Robolectric.

## Never
- Add a dependency that isn't in SPEC.md → Tech stack, unless the feature plan explicitly approves it
- Add the `INTERNET` permission or any network code
- Use destructive Room migrations or `fallbackToDestructiveMigration`. Every schema change gets a migration, a bumped DB version, and a committed exported schema.
- Hard-delete user data
- Skip, `@Ignore`, delete or weaken a test to make the gate pass
- Write Java source files or XML layouts
