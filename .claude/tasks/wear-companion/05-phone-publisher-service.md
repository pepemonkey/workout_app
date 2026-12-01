# Task 05: Phone: state publisher, Data Layer sink, listener service, wiring

Feature: `wear-companion`. This task is one part of `.claude/tasks/wear-companion/plan.md`. Build only this part.

## Goal
The phone keeps the watch's copy of the state current (a Data Layer DataItem) and applies commands the watch sends (MessageClient). Both start with the app process.

## Context
- `app/src/main/java/dev/workout/wear/WatchStateMapper.kt` (`buildWatchState`), `WatchCommandHandler.kt` (tasks 03, 04).
- `shared/.../wear/protocol/WearPaths.kt` (`STATE`, `STATE_KEY`, `COMMAND`) and `WearJson.kt`.
- `app/src/main/java/dev/workout/App.kt` and `AppContainer.kt` (manual DI; `applicationScope`).
- `app/src/main/AndroidManifest.xml`.
- Test helpers: `app/src/test/java/dev/workout/testing/DatabaseTest.kt`.

## Changes
1. `gradle/libs.versions.toml`:
   - versions: `playServicesWearable = "20.0.1"`.
   - libraries: `play-services-wearable = { group = "com.google.android.gms", name = "play-services-wearable", version.ref = "playServicesWearable" }`, `kotlinx-coroutines-play-services = { group = "org.jetbrains.kotlinx", name = "kotlinx-coroutines-play-services", version.ref = "coroutines" }`.
2. `app/build.gradle.kts`: `implementation(libs.play.services.wearable)`, `implementation(libs.kotlinx.coroutines.play.services)`.
3. Create `app/src/main/java/dev/workout/wear/WatchStatePublisher.kt`:
   ```kotlin
   fun interface WatchStateSink { suspend fun publish(bytes: ByteArray) }

   class WatchStatePublisher(
       private val routineRepository: RoutineRepository,
       private val sessionRepository: SessionRepository,
       private val sink: WatchStateSink,
   ) {
       /** Collects combine(observeRoutines(), observeInProgressSession()) → buildWatchState →
        *  distinctUntilChanged → sink.publish(WearJson.encodeState(it)). A sink failure is logged
        *  (android.util.Log.w) and collection continues; CancellationException is rethrown. */
       fun start(scope: CoroutineScope): Job
   }
   ```
4. Create `app/src/main/java/dev/workout/wear/DataLayerStateSink.kt`:
   ```kotlin
   class DataLayerStateSink(context: Context) : WatchStateSink {
       // Wearable.getDataClient(context.applicationContext)
       override suspend fun publish(bytes: ByteArray) {
           val request = PutDataMapRequest.create(WearPaths.STATE).apply {
               dataMap.putByteArray(WearPaths.STATE_KEY, bytes)
           }.asPutDataRequest().setUrgent()
           dataClient.putDataItem(request).await()   // kotlinx.coroutines.tasks.await
       }
   }
   ```
5. Create `app/src/main/java/dev/workout/wear/PhoneWearListenerService.kt`:
   ```kotlin
   class PhoneWearListenerService : WearableListenerService() {
       override fun onMessageReceived(event: MessageEvent) {
           if (event.path != WearPaths.COMMAND) return
           val command = WearJson.decodeCommand(event.data) ?: return
           val container = (application as App).container
           // Called one message at a time on a background thread; runBlocking keeps commands in order.
           runBlocking { container.watchCommandHandler.handle(command) }
       }
   }
   ```
6. `AppContainer.kt`: add
   - `val watchCommandHandler: WatchCommandHandler by lazy { WatchCommandHandler(routineRepository, sessionRepository) }`
   - `val watchStatePublisher: WatchStatePublisher by lazy { WatchStatePublisher(routineRepository, sessionRepository, DataLayerStateSink(appContext)) }`
7. `App.kt` `onCreate`: after the seed launch, `container.watchStatePublisher.start(container.applicationScope)`.
8. `app/src/main/AndroidManifest.xml`, inside `<application>`:
   ```xml
   <service android:name=".wear.PhoneWearListenerService" android:exported="true">
       <intent-filter>
           <action android:name="com.google.android.gms.wearable.MESSAGE_RECEIVED" />
           <data android:scheme="wear" android:host="*" android:pathPrefix="/workout" />
       </intent-filter>
   </service>
   ```
   Do **not** add any permission.

## Tests (required)
- `app/src/test/java/dev/workout/wear/WatchStatePublisherTest.kt` (extends `DatabaseTest`, Robolectric, `runTest`). Use a fake sink that decodes each publish with `WearJson.decodeState` into a `MutableList<WatchState>`. Start the publisher with `backgroundScope` (or a child scope you cancel at the end); use `advanceUntilIdle()` or poll with `withTimeout` + `yield`/small `delay` as needed for Room flows (Room flows run on real threads, so prefer waiting with a timeout loop, e.g. `withTimeout(5_000) { while (published.size < n) delay(10) }` under `withContext(Dispatchers.Default)`).
  - `publishesInitialState`: seed, start → first published state has the seeded routines and `session == null`.
  - `publishesWhenSessionStartsAndChanges`: start a session → a state with that session appears; `setSetCompleted(firstSet, true)` → a later state shows that set completed.
  - `publishesNullSessionAfterFinish`: finish (or discard) → the last state has `session == null`.
  - `sinkFailureDoesNotStopPublishing`: a sink that throws on its first call, then records → after a later change, a state is still recorded.
  - `doesNotRepublishUnchangedState`: after the initial publish, `updateNotes(...)` on an in-progress session (notes aren't in WatchState) does not add a new identical state (assert no two consecutive published states are equal).

## Constraints
- New dependencies: only the two listed above (approved in the plan).
- No `INTERNET` permission, no other network code.
- Existing tests may change only where listed here: none.

## Done when
- Gate passes: the command is given in your prompt.
- Every item in Changes and Tests is done, and nothing beyond them.
