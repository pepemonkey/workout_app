# Task 09: Watch: screens and navigation

Feature: `wear-companion`. This task is one part of `.claude/tasks/wear-companion/plan.md`. Build only this part.

## Goal
The watch UI: Home (routines) → Session (one exercise at a time) → Set editor, and Finish. Navigation follows the phone's state: a session appearing opens it; a session disappearing returns to Home.

## Context
- ViewModels (tasks 07, 08): `ui/home/HomeViewModel.kt`, `ui/session/SessionViewModel.kt`, `ui/seteditor/SetEditorViewModel.kt`, `ui/finish/FinishViewModel.kt`, each with a companion `factory(...)`. Text helpers: `ui/WatchText.kt`.
- `wear/src/main/java/dev/workout/wear/MainActivity.kt` (placeholder), `WearApp.kt`, `WearContainer.kt`.
- Libraries available: Wear Compose **Material** (`androidx.wear.compose.material.*`: `MaterialTheme`, `Scaffold`, `TimeText`, `PositionIndicator`, `Vignette`, `Chip`, `ChipDefaults`, `ToggleChip`, `SplitToggleChip`, `ToggleChipDefaults`, `CompactChip`, `Button`, `CompactButton`, `ButtonDefaults`, `Text`, `ListHeader`), Wear Compose Foundation (`androidx.wear.compose.foundation.lazy.ScalingLazyColumn`, `items`, `rememberScalingLazyListState`), Wear Compose Navigation (`SwipeDismissableNavHost`, `rememberSwipeDismissableNavController`, `composable`). Do **not** use Wear Material3 or `material-icons`; use text labels like "−" and "+".

## Changes
All under `wear/src/main/java/dev/workout/wear/ui/`.
1. `components/StepperRow.kt`: `@Composable fun StepperRow(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit)` — a label line above a row: `CompactButton("−")`, the value text (centered, weight 1f), `CompactButton("+")`. Give the buttons content descriptions "Decrease $label" / "Increase $label".
2. `components/ScreenList.kt`: `@Composable fun ScreenList(content: ScalingLazyListScope.() -> Unit)` — `Scaffold(timeText = { TimeText() }, vignette, positionIndicator = { PositionIndicator(listState) })` around a full-size `ScalingLazyColumn(state = listState)`. Every screen uses it.
3. `home/HomeScreen.kt`: `HomeScreen(viewModel: HomeViewModel)` — `ListHeader("Workouts")`; loading → a "Connecting to phone…" text; error → the error text plus a `CompactChip("Retry")` calling `refresh()`; each routine a `Chip(label = name, secondaryLabel = "$exerciseCount exercises", onClick = { start(id) })`. Empty list (not loading) → "No routines on phone".
4. `session/SessionScreen.kt`: `SessionScreen(viewModel, onEditSet: (setId: String) -> Unit, onFinish: () -> Unit)`:
   - `ListHeader`: exercise name; under it a small text "${index + 1}/$count" and `WatchText.exerciseTarget(exercise)` when non-empty.
   - One `SplitToggleChip` per set: label "Set N", secondaryLabel `WatchText.logged(set, kind)`, `checked = set.completed`, `onCheckedChange = { toggleSet(set.id, it) }`, `onClick = { onEditSet(set.id) }`, toggle control = checkbox (`ToggleChipDefaults.checkboxIcon(checked)` or the `Checkbox` composable — whichever the library version offers).
   - Then buttons: "Previous" (only if `hasPrevious`), "Next" (if `!isLast`) or "Finish" (if `isLast`, calls `onFinish`). Also a "Finish" chip at the bottom when not last, so you can end early.
   - Error text when `error != null`. Loading → "Connecting…".
5. `seteditor/SetEditorScreen.kt`: `SetEditorScreen(viewModel, onClose: () -> Unit)`: header "$exerciseName · Set $setNumber"; `StepperRow`s by kind — WEIGHTS: Reps (`reps.toString()`), Weight (`Weight.format(weight)`); CARDIO: Time (`Cardio.formatTime`), Distance (`Cardio.formatDistanceWithUnit`), Incline (`Cardio.formatIncline(incline) + "%"`); SWIM: Count, Interval (`Swim.formatInterval`). Then a "Done" `Chip` → `done()`. `LaunchedEffect(closed) { if (closed) onClose() }`. `missing` → `LaunchedEffect` that calls `onClose()`.
6. `finish/FinishScreen.kt`: `FinishScreen(viewModel)`: header "Next time"; per item a small title (name) then `StepperRow`s — WEIGHTS: Sets, Reps, Weight; CARDIO: Time, Distance, Incline; SWIM: Count (reps), Yards (`Swim.formatYardsWithUnit`), Interval. Then a "Save" `Chip` (disabled while `saving`, label "Saving…" then) and a "Discard" chip whose label is "Tap again to discard" when `confirmDiscard`. Error text when set.
7. `navigation/WearNavHost.kt`: `@Composable fun WearNavHost(container: WearContainer)`:
   - `val navController = rememberSwipeDismissableNavController()`; routes: `"home"` (start), `"session"`, `"set/{setId}"`, `"finish"`.
   - Each destination creates its ViewModel with `viewModel(factory = XViewModel.factory(container, ...))` (the set editor reads `setId` from the back stack entry arguments).
   - `val state by container.phoneLink.state.collectAsStateWithLifecycle()`; `val sessionId = state?.session?.id`.
     `LaunchedEffect(sessionId) { if (sessionId != null) { if (navController.currentDestination?.route == "home") navController.navigate("session") } else if (navController.currentDestination?.route != "home") navController.popBackStack("home", inclusive = false) }`.
   - Session: `onEditSet = { navController.navigate("set/$it") }`, `onFinish = { navController.navigate("finish") }`. Set editor: `onClose = { navController.popBackStack() }`.
8. `MainActivity.kt`: `setContent { MaterialTheme { WearNavHost((application as WearApp).container) } }`.

## Tests (required)
- No new unit tests are required (Compose UI tests are optional for this project). Don't change the ViewModels' behaviour; if you find you must, add a test for that change.

## Constraints
- No new dependencies. Only files under `wear/`.
- No business logic in composables: they read `uiState` and call ViewModel functions. The navigation `LaunchedEffect` above is the only state-driven logic.
- Existing tests may change only where listed here: none.

## Done when
- Gate passes: the command is given in your prompt.
- Every item in Changes and Tests is done, and nothing beyond them.
