# Task 06: `:wear` module skeleton and `PhoneLink`

Feature: `wear-companion`. This task is one part of `.claude/tasks/wear-companion/plan.md`. Build only this part.

## Goal
A Wear OS app module that builds, launches to a placeholder screen, and has the link to the phone: a `PhoneLink` interface with a real Data Layer implementation. Screens come in later tasks.

## Context
- `app/build.gradle.kts` and `gradle/libs.versions.toml` (compose BOM, activity-compose, lifecycle, coroutines, turbine; `play-services-wearable` and `kotlinx-coroutines-play-services` added in task 05).
- `:shared` module: `dev.workout.wear.protocol` (`WatchState`, `WatchCommand`, `WearPaths`, `WearJson`).
- The phone publishes the state as a DataItem at `WearPaths.STATE` with the bytes under `WearPaths.STATE_KEY`, and receives commands as messages on `WearPaths.COMMAND` (see `app/src/main/java/dev/workout/wear/`).
- AGP 9 has built-in Kotlin: apply only `android-application` and `kotlin-compose` (no `kotlin-android`).

## Changes
1. `gradle/libs.versions.toml`:
   - versions: `wearCompose = "1.7.2"`.
   - libraries: `androidx-wear-compose-material = { group = "androidx.wear.compose", name = "compose-material", version.ref = "wearCompose" }`, `androidx-wear-compose-foundation = { ..., name = "compose-foundation", ... }`, `androidx-wear-compose-navigation = { ..., name = "compose-navigation", ... }`.
2. `settings.gradle.kts`: include `:wear`.
3. Create `wear/build.gradle.kts`:
   - plugins: `alias(libs.plugins.android.application)`, `alias(libs.plugins.kotlin.compose)`.
   - `android { namespace = "dev.workout.wear"; compileSdk { version = release(37) { minorApiLevel = 2 } }; defaultConfig { applicationId = "dev.workout"; minSdk = 33; targetSdk = 37; versionCode = 300; versionName = "0.3.0" }; compileOptions Java 17; buildFeatures { compose = true } }`.
     **applicationId must be exactly `dev.workout`** (same as the phone; the Data Layer only connects apps with the same id). The versionCode/versionName lines must use exactly the `versionCode = N` / `versionName = "X.Y.Z"` form (a release script edits them with sed).
   - dependencies: `implementation(project(":shared"))`, `platform(libs.androidx.compose.bom)`, `libs.androidx.compose.ui`, `libs.androidx.compose.ui.tooling.preview`, `libs.androidx.activity.compose`, `libs.androidx.core.ktx`, `libs.androidx.lifecycle.runtime.compose`, `libs.androidx.lifecycle.viewmodel.compose`, `libs.androidx.wear.compose.material`, `libs.androidx.wear.compose.foundation`, `libs.androidx.wear.compose.navigation`, `libs.play.services.wearable`, `libs.kotlinx.coroutines.android`, `libs.kotlinx.coroutines.play.services`; `debugImplementation(libs.androidx.compose.ui.tooling)`; tests: `testImplementation(libs.junit)`, `libs.kotlinx.coroutines.test`, `libs.turbine`.
4. `wear/src/main/AndroidManifest.xml`:
   - `<uses-feature android:name="android.hardware.type.watch" />`
   - `<application android:name=".WearApp" android:label="@string/app_name" android:icon="@drawable/ic_launcher" android:theme="@android:style/Theme.DeviceDefault" android:supportsRtl="true">`
   - `<meta-data android:name="com.google.android.wearable.standalone" android:value="false" />`
   - `<activity android:name=".MainActivity" android:exported="true" android:taskAffinity="">` with MAIN / LAUNCHER intent filter.
   - No permissions.
5. `wear/src/main/res/values/strings.xml`: `app_name` = `Workout`.
6. `wear/src/main/res/drawable/ic_launcher.xml`: a simple 108dp vector drawable (e.g. a filled circle with a dumbbell-ish rectangle). Keep it small.
7. `wear/src/main/java/dev/workout/wear/data/PhoneLink.kt`:
   ```kotlin
   interface PhoneLink {
       /** Latest state from the phone; null until one has been received. */
       val state: StateFlow<WatchState?>
       /** Sends [command] to the phone. False if no phone is connected or sending failed. Never throws (except CancellationException). */
       suspend fun send(command: WatchCommand): Boolean
   }
   ```
8. `wear/src/main/java/dev/workout/wear/data/DataLayerPhoneLink.kt` — `class DataLayerPhoneLink(context: Context, scope: CoroutineScope) : PhoneLink, DataClient.OnDataChangedListener`:
   - Uses `Wearable.getDataClient`, `getMessageClient`, `getNodeClient` with the application context.
   - `init`: `dataClient.addListener(this)`; then `scope.launch { loadCurrent() }`.
   - `loadCurrent()`: `dataClient.getDataItems(Uri.Builder().scheme("wear").path(WearPaths.STATE).build()).await()`; decode the first item; always `release()` the buffer (try/finally); catch exceptions (rethrow CancellationException) and leave state as is.
   - `onDataChanged(events)`: for each event with `type == DataEvent.TYPE_CHANGED` and `dataItem.uri.path == WearPaths.STATE`, decode it.
   - decode: `DataMapItem.fromDataItem(item).dataMap.getByteArray(WearPaths.STATE_KEY)` → `WearJson.decodeState` → if non-null, set the `MutableStateFlow`.
   - `send`: `nodeClient.connectedNodes.await()`; pick the first `isNearby` node, else the first node; none → false. `messageClient.sendMessage(node.id, WearPaths.COMMAND, WearJson.encodeCommand(command)).await()`; true. Any exception except CancellationException → false.
9. `wear/src/main/java/dev/workout/wear/WearContainer.kt`: `class WearContainer(context: Context) { val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate); val phoneLink: PhoneLink by lazy { DataLayerPhoneLink(context.applicationContext, appScope) } }`.
10. `wear/src/main/java/dev/workout/wear/WearApp.kt`: `class WearApp : Application() { lateinit var container: WearContainer private set; override fun onCreate() { super.onCreate(); container = WearContainer(this) } }`.
11. `wear/src/main/java/dev/workout/wear/MainActivity.kt`: `ComponentActivity`; `setContent { MaterialTheme { /* wear material */ Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Workout") } } }`. (Replaced in task 09.)
12. `wear/src/test/java/dev/workout/wear/testing/FakePhoneLink.kt` (test source):
    ```kotlin
    class FakePhoneLink(initial: WatchState? = null) : PhoneLink {
        val mutableState = MutableStateFlow(initial)
        override val state: StateFlow<WatchState?> = mutableState
        val sent = mutableListOf<WatchCommand>()
        var reachable = true
        override suspend fun send(command: WatchCommand): Boolean { if (!reachable) return false; sent += command; return true }
    }
    ```
13. `wear/src/test/java/dev/workout/wear/testing/MainDispatcherRule.kt`: same as `app/src/test/java/dev/workout/testing/ViewModelTestSupport.kt`'s `MainDispatcherRule` and `awaitUntil` (copy both, package `dev.workout.wear.testing`).

## Tests (required)
- `wear/src/test/java/dev/workout/wear/testing/FakePhoneLinkTest.kt`: `recordsSentCommands` (two sends → `sent` has both, in order, both return true); `unreachableReturnsFalse` (reachable = false → send false, nothing recorded). (This proves the wear module's test setup works.)

## Constraints
- New dependencies: only the three wear compose libraries above (approved in the plan).
- No `INTERNET` permission, no XML layouts, Kotlin only.
- Existing tests may change only where listed here: none.

## Done when
- Gate passes: the command is given in your prompt (it builds `:wear` too).
- Every item in Changes and Tests is done, and nothing beyond them.
