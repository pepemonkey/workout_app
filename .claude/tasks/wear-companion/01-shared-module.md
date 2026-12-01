# Task 01: `:shared` module; move Weight, Cardio and Swim into it

Feature: `wear-companion`. This task is one part of `.claude/tasks/wear-companion/plan.md`. Build only this part.

## Goal
Add an Android library module `:shared` that both the phone app and (later) the watch app depend on. Move the value helpers `Weight`, `Cardio` (with `ExerciseKind`) and `Swim` into it **keeping the package `dev.workout.domain.model`**, so no import anywhere changes. Gate stays green.

## Context
- `settings.gradle.kts` includes only `:app`. Root `build.gradle.kts` declares plugins with `apply false`.
- `gradle/libs.versions.toml` has `android-application` (AGP 9.5.3, which has built-in Kotlin: no separate `kotlin-android` plugin is needed or allowed), `kotlin-serialization`, etc.
- `app/build.gradle.kts`: compileSdk `release(37) { minorApiLevel = 2 }`, minSdk 33, Java 17.
- Files to move (read them first; they only use `kotlin.*` and `java.math.*`):
  - `app/src/main/java/dev/workout/domain/model/Weight.kt`
  - `app/src/main/java/dev/workout/domain/model/Cardio.kt` (contains `enum class ExerciseKind`)
  - `app/src/main/java/dev/workout/domain/model/Swim.kt`
  - tests `app/src/test/java/dev/workout/domain/WeightTest.kt`, `CardioTest.kt`, `SwimTest.kt` (pure JUnit, no Robolectric)

## Changes
1. `gradle/libs.versions.toml`: add plugin `android-library = { id = "com.android.library", version.ref = "agp" }`.
2. Root `build.gradle.kts`: add `alias(libs.plugins.android.library) apply false`.
3. `settings.gradle.kts`: `include(":app", ":shared")` (or a second `include(":shared")`).
4. Create `shared/build.gradle.kts`:
   - plugins: `alias(libs.plugins.android.library)`, `alias(libs.plugins.kotlin.serialization)`.
   - `android { namespace = "dev.workout.shared"; compileSdk { version = release(37) { minorApiLevel = 2 } }; defaultConfig { minSdk = 33 }; compileOptions { Java 17 both } }`.
   - dependencies: `api(libs.kotlinx.serialization.json)`, `testImplementation(libs.junit)`.
5. Create `shared/src/main/AndroidManifest.xml` containing only `<manifest />` (namespace comes from Gradle). Skip it if the build doesn't need it.
6. Move the three source files to `shared/src/main/java/dev/workout/domain/model/` with **identical content** (same package). Delete the originals under `app/`.
7. Move the three test files to `shared/src/test/java/dev/workout/domain/` with identical content. Delete the originals under `app/`.
8. `app/build.gradle.kts`: add `implementation(project(":shared"))` to dependencies.

## Tests (required)
- No new tests. The moved `WeightTest`, `CardioTest`, `SwimTest` must run and pass from `:shared` (the gate's `test` task runs every module), unchanged.

## Constraints
- Don't change any code in the moved files or in their tests, other than their location.
- No other dependencies or plugins.
- Existing tests may change only where listed here: the three moved test files (location only).

## Done when
- Gate passes: the command is given in your prompt.
- Every item in Changes and Tests is done, and nothing beyond them.
