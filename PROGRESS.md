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
