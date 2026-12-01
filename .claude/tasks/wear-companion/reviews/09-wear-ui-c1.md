# Review: 09-wear-ui, cycle 1 — CHANGES NEEDED

Gate passes and the screens are close. Two blocking issues:

1. **Previous/Next are clipped.** `SessionScreen.kt`, the `item(key = "step")` row uses Wear `Button` / `OutlinedButton`, which are fixed-size 52dp circles; "Previous" and "Next" won't fit. Replace the row with two full-width chips, one per item: `item(key = "previous") { if (state.hasPrevious) Chip(label = { Text("Previous") }, onClick = viewModel::previous, colors = ChipDefaults.secondaryChipColors(), modifier = Modifier.fillMaxWidth()) }` and `item(key = "next") { Chip(label = { Text(if (state.isLast) "Finish" else "Next") }, onClick = if (state.isLast) onFinish else viewModel::next, modifier = Modifier.fillMaxWidth()) }`. Keep the separate early-"Finish" chip when not last, but give it `ChipDefaults.secondaryChipColors()` so "Next" is the primary action.

2. **No way back into a running workout from Home.** If you swipe back from Session to Home while the session is still IN_PROGRESS, the nav `LaunchedEffect(sessionId)` doesn't fire again, and tapping a routine sends `Start`, which the phone rejects (a session already exists) — so the user is stuck. Fix:
   - `ui/home/HomeViewModel.kt`: add `val inProgressRoutineName: String? = null` to `HomeUiState`, filled from `state?.session?.routineName`.
   - `ui/home/HomeScreen.kt`: add an `onResume: () -> Unit` parameter. When `inProgressRoutineName != null`, show as the first item after the header a `Chip(label = { Text("Resume") }, secondaryLabel = { Text(name) }, onClick = onResume, fillMaxWidth)`, and **don't** show the routine list chips (starting another would be rejected); show a small caption "Finish or discard it to start another" instead.
   - `ui/navigation/WearNavHost.kt`: pass `onResume = { navController.navigate(ROUTE_SESSION) }`.
   - Test in `wear/src/test/java/dev/workout/wear/ui/HomeViewModelTest.kt`: `inProgressRoutineNameFromSession` — state with a session for routine "Push" → `inProgressRoutineName == "Push"`; state with `session = null` → null.

Nothing else should change.
