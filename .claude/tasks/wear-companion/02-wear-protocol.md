# Task 02: Wear protocol DTOs and JSON codec (`:shared`)

Feature: `wear-companion`. This task is one part of `.claude/tasks/wear-companion/plan.md`. Build only this part.

## Goal
Define the messages the phone and watch exchange over the Wear Data Layer, as kotlinx.serialization classes, plus an encoder/decoder. The phone publishes a `WatchState`; the watch sends `WatchCommand`s.

## Context
- Module `:shared` (task 01) already has the kotlinx-serialization plugin and `api(libs.kotlinx.serialization.json)`.
- `ExerciseKind` (enum WEIGHTS, CARDIO, SWIM) is in `shared/src/main/java/dev/workout/domain/model/Cardio.kt`. Enums serialize by name.

## Changes
All new files in `shared/src/main/java/dev/workout/wear/protocol/`, package `dev.workout.wear.protocol`.

1. `WearPaths.kt`:
   ```kotlin
   object WearPaths {
       /** DataItem the phone publishes; the DataMap holds the encoded WatchState under STATE_KEY. */
       const val STATE = "/workout/state"
       const val STATE_KEY = "json"
       /** MessageClient path for watch → phone commands; payload = encoded WatchCommand. */
       const val COMMAND = "/workout/command"
   }
   ```
2. `WatchState.kt` (all `@Serializable data class`):
   ```kotlin
   data class WatchState(val routines: List<WatchRoutine>, val session: WatchSession?)
   data class WatchRoutine(val id: String, val name: String, val exerciseCount: Int)
   data class WatchSession(val id: String, val routineId: String, val routineName: String, val exercises: List<WatchSessionExercise>)
   data class WatchSessionExercise(
       val id: String,            // session exercise id
       val exerciseId: String,    // routine exercise id
       val name: String,
       val kind: ExerciseKind,
       val sets: List<WatchSet>,
       /** Suggested next-time target; null if the exercise is no longer in the routine. */
       val next: WatchNextTarget?,
   ) { val isDone: Boolean get() = sets.isNotEmpty() && sets.all { it.completed } }
   data class WatchSet(
       val id: String, val setNumber: Int, val completed: Boolean,
       val targetReps: Int, val targetWeight: Double,
       val targetDurationSec: Int = 0, val targetDistance: Double = 0.0, val targetIncline: Double = 0.0,
       val targetIntervalSec: Int = 0, val targetYards: Int = 0,
       val reps: Int? = null, val weight: Double? = null,
       val durationSec: Int? = null, val distance: Double? = null, val incline: Double? = null,
       val intervalSec: Int? = null,
   )
   data class WatchNextTarget(
       val exerciseId: String, val sets: Int, val reps: Int, val weight: Double,
       val durationSec: Int = 0, val distance: Double = 0.0, val incline: Double = 0.0,
       val intervalSec: Int = 0, val yards: Int = 0,
   )
   ```
   `isDone` is a computed property (not serialized; a getter-only property is skipped by kotlinx.serialization).
3. `WatchCommand.kt`: `@Serializable sealed interface WatchCommand` with these `@Serializable` subclasses, each with an explicit `@SerialName`:
   - `data object RequestState` → `"request_state"`
   - `Start(routineId: String)` → `"start"`
   - `SetCompleted(setId: String, completed: Boolean)` → `"set_completed"`
   - `UpdateReps(setId: String, reps: Int)` → `"update_reps"`
   - `UpdateWeight(setId: String, weight: Double)` → `"update_weight"`
   - `UpdateDuration(setId: String, durationSec: Int)` → `"update_duration"`
   - `UpdateDistance(setId: String, distance: Double)` → `"update_distance"`
   - `UpdateIncline(setId: String, incline: Double)` → `"update_incline"`
   - `UpdateInterval(setId: String, intervalSec: Int)` → `"update_interval"`
   - `Finish(sessionId: String, targets: List<WatchNextTarget>)` → `"finish"`
   - `Discard(sessionId: String)` → `"discard"`
   Declare them nested inside the interface (`WatchCommand.Start` etc.).
4. `WearJson.kt`:
   ```kotlin
   object WearJson {
       val json: Json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
       fun encodeState(state: WatchState): ByteArray      // UTF-8 of json.encodeToString
       fun decodeState(bytes: ByteArray): WatchState?     // null if the bytes can't be parsed
       fun encodeCommand(command: WatchCommand): ByteArray
       fun decodeCommand(bytes: ByteArray): WatchCommand? // null if the bytes can't be parsed
   }
   ```
   Encode commands with the `WatchCommand.serializer()` (polymorphic sealed), so the JSON carries a `"type"` discriminator.

## Tests (required)
- `shared/src/test/java/dev/workout/wear/protocol/WearJsonTest.kt`
  - `everyCommandRoundTrips`: each of the 11 command kinds (with non-default values, e.g. weight 137.5, distance 3.25) → `encodeCommand` → `decodeCommand` equals the original.
  - `stateRoundTrips`: a `WatchState` with 2 routines and a session holding one WEIGHTS exercise (2 sets, one with logged reps/weight, one with nulls, `next` set), one CARDIO and one SWIM exercise (one with `next = null`) round-trips equal.
  - `stateWithoutSessionRoundTrips`: `WatchState(routines = listOf(...), session = null)` round-trips.
  - `commandJsonHasTypeDiscriminator`: `String(encodeCommand(WatchCommand.Start("r1")))` contains `"type":"start"` and `"routineId":"r1"`.
  - `garbageDecodesToNull`: `decodeCommand("nope".toByteArray())` and `decodeState(byteArrayOf(1,2,3))` are null.
  - `unknownFieldsAreIgnored`: decoding a state JSON string with an extra top-level field `"future":1` still works.
  - `isDoneIsComputed`: an exercise with all sets completed is done; with none, or with zero sets, it isn't.

## Constraints
- No new dependencies. Only files under `shared/`.
- Existing tests may change only where listed here: none.

## Done when
- Gate passes: the command is given in your prompt.
- Every item in Changes and Tests is done, and nothing beyond them.
