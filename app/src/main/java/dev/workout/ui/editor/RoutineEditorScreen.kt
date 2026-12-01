package dev.workout.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.workout.domain.model.Cardio
import dev.workout.domain.model.ExerciseKind
import dev.workout.domain.model.RoutineDraft
import dev.workout.domain.model.Swim
import dev.workout.domain.model.Weight
import dev.workout.ui.components.NumberStepper

@Composable
fun RoutineEditorDestination(viewModel: RoutineEditorViewModel, onClose: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.close) {
        if (state.close) {
            viewModel.onClosed()
            onClose()
        }
    }
    BackHandler(enabled = !state.close) { viewModel.onBack() }
    RoutineEditorScreen(state, viewModel)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoutineEditorScreen(state: RoutineEditorUiState, vm: RoutineEditorViewModel) {
    val editable = !state.locked && !state.saving
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (state.isNew) "New routine" else "Edit routine") },
                navigationIcon = { TextButton(onClick = vm::onBack) { Text("Back") } },
                actions = {
                    if (state.canDelete) {
                        TextButton(onClick = vm::onDeleteClick) {
                            Text("Delete", color = MaterialTheme.colorScheme.error)
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (!state.loading && !state.notFound && !state.locked) {
                Surface(tonalElevation = 3.dp) {
                    Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp)) {
                        (state.error ?: state.problems.firstOrNull()?.takeIf { state.dirty || !state.isNew })
                            ?.let {
                                Text(
                                    it,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(bottom = 8.dp),
                                )
                            }
                        Button(
                            onClick = vm::onSave,
                            enabled = state.canSave,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(if (state.saving) "Saving…" else "Save") }
                    }
                }
            }
        },
    ) { padding ->
        when {
            state.loading -> Centered(padding) { CircularProgressIndicator() }
            state.notFound -> Centered(padding) { Text("This routine isn't available.") }
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().consumeWindowInsets(padding).imePadding(),
                contentPadding = PaddingValues(
                    start = 12.dp,
                    end = 12.dp,
                    top = padding.calculateTopPadding() + 8.dp,
                    bottom = padding.calculateBottomPadding() + 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (state.locked) {
                    item(key = "locked") {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                            ),
                        ) {
                            Text(
                                "This routine has a workout in progress. Finish or discard it before " +
                                    "editing or deleting the routine.",
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }
                item(key = "name") {
                    OutlinedTextField(
                        value = state.name,
                        onValueChange = vm::onNameChange,
                        label = { Text("Routine name") },
                        singleLine = true,
                        enabled = editable,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                itemsIndexed(state.exercises, key = { _, row -> row.key }) { index, row ->
                    ExerciseCard(
                        row = row,
                        isFirst = index == 0,
                        isLast = index == state.exercises.lastIndex,
                        editable = editable,
                        vm = vm,
                    )
                }
                if (editable) {
                    item(key = "add") {
                        OutlinedButton(onClick = vm::onAddExercise, modifier = Modifier.fillMaxWidth()) {
                            Text("+ Add exercise")
                        }
                    }
                }
            }
        }
    }

    if (state.showDiscardConfirm) {
        AlertDialog(
            onDismissRequest = vm::onDiscardDismiss,
            title = { Text("Discard changes?") },
            text = { Text("Your changes to this routine won't be saved.") },
            confirmButton = { TextButton(onClick = vm::onDiscardConfirm) { Text("Discard") } },
            dismissButton = { TextButton(onClick = vm::onDiscardDismiss) { Text("Keep editing") } },
        )
    }
    if (state.showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = vm::onDeleteDismiss,
            title = { Text("Delete routine?") },
            text = { Text("\"${state.name}\" will be removed. Workouts already in History are kept.") },
            confirmButton = { TextButton(onClick = vm::onDeleteConfirm) { Text("Delete") } },
            dismissButton = { TextButton(onClick = vm::onDeleteDismiss) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ExerciseCard(
    row: ExerciseRow,
    isFirst: Boolean,
    isLast: Boolean,
    editable: Boolean,
    vm: RoutineEditorViewModel,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = row.name,
                    onValueChange = { vm.onExerciseNameChange(row.key, it) },
                    label = { Text("Exercise") },
                    singleLine = true,
                    enabled = editable,
                    modifier = Modifier.weight(1f),
                )
                if (editable) {
                    SmallButton("↑", "Move up", enabled = !isFirst) { vm.onMoveUp(row.key) }
                    SmallButton("↓", "Move down", enabled = !isLast) { vm.onMoveDown(row.key) }
                    SmallButton("✕", "Remove exercise") { vm.onRemoveExercise(row.key) }
                }
            }
            if (editable) {
                Row(
                    modifier = Modifier.padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = row.kind == ExerciseKind.WEIGHTS,
                        onClick = { vm.onKindChange(row.key, ExerciseKind.WEIGHTS) },
                        label = { Text("Weights") },
                    )
                    FilterChip(
                        selected = row.kind == ExerciseKind.CARDIO,
                        onClick = { vm.onKindChange(row.key, ExerciseKind.CARDIO) },
                        label = { Text("Cardio") },
                    )
                    FilterChip(
                        selected = row.kind == ExerciseKind.SWIM,
                        onClick = { vm.onKindChange(row.key, ExerciseKind.SWIM) },
                        label = { Text("Swim") },
                    )
                }
            }
            if (editable && row.kind == ExerciseKind.CARDIO) {
                Labeled("Time (min)") {
                    NumberStepper(
                        value = Cardio.formatTimeField(row.durationSec),
                        keyboardType = KeyboardType.Ascii,
                        parse = Cardio::parseTime,
                        onValue = { vm.onDurationChange(row.key, it) },
                        onMinus = { vm.onDurationStep(row.key, -1) },
                        onPlus = { vm.onDurationStep(row.key, 1) },
                        modifier = Modifier.weight(1f),
                    )
                }
                Labeled("Distance (mi)") {
                    NumberStepper(
                        value = Cardio.formatDistance(row.distance),
                        keyboardType = KeyboardType.Decimal,
                        parse = { it.toDoubleOrNull()?.takeIf { n -> n >= 0 } },
                        onValue = { vm.onDistanceChange(row.key, it) },
                        onMinus = { vm.onDistanceStep(row.key, -1) },
                        onPlus = { vm.onDistanceStep(row.key, 1) },
                        modifier = Modifier.weight(1f),
                    )
                }
                Labeled("Incline (%)") {
                    NumberStepper(
                        value = Cardio.formatIncline(row.incline),
                        keyboardType = KeyboardType.Decimal,
                        parse = { it.toDoubleOrNull()?.takeIf { n -> n >= 0 } },
                        onValue = { vm.onInclineChange(row.key, it) },
                        onMinus = { vm.onInclineStep(row.key, -1) },
                        onPlus = { vm.onInclineStep(row.key, 1) },
                        modifier = Modifier.weight(1f),
                    )
                }
            } else if (editable && row.kind == ExerciseKind.SWIM) {
                Labeled("Count") {
                    NumberStepper(
                        value = row.reps.toString(),
                        keyboardType = KeyboardType.Number,
                        parse = { it.toIntOrNull()?.takeIf { n -> n >= 0 } },
                        onValue = { vm.onRepsChange(row.key, it) },
                        onMinus = { vm.onRepsStep(row.key, -1) },
                        onPlus = { vm.onRepsStep(row.key, 1) },
                        modifier = Modifier.weight(1f),
                    )
                }
                Labeled("Yards") {
                    NumberStepper(
                        value = row.yards.toString(),
                        keyboardType = KeyboardType.Number,
                        parse = { it.toIntOrNull()?.takeIf { n -> n >= 0 } },
                        onValue = { vm.onYardsChange(row.key, it) },
                        onMinus = { vm.onYardsStep(row.key, -1) },
                        onPlus = { vm.onYardsStep(row.key, 1) },
                        modifier = Modifier.weight(1f),
                    )
                }
                Labeled("Interval") {
                    NumberStepper(
                        value = Cardio.formatTimeField(row.intervalSec),
                        keyboardType = KeyboardType.Ascii,
                        parse = Cardio::parseTime,
                        onValue = { vm.onIntervalChange(row.key, it) },
                        onMinus = { vm.onIntervalStep(row.key, -1) },
                        onPlus = { vm.onIntervalStep(row.key, 1) },
                        modifier = Modifier.weight(1f),
                    )
                }
            } else if (editable) {
                Labeled("Sets") {
                    NumberStepper(
                        value = row.sets.toString(),
                        keyboardType = KeyboardType.Number,
                        parse = { it.toIntOrNull()?.takeIf { n -> n >= RoutineDraft.MIN_SETS } },
                        onValue = { vm.onSetsChange(row.key, it) },
                        onMinus = { vm.onSetsStep(row.key, -1) },
                        onPlus = { vm.onSetsStep(row.key, 1) },
                        modifier = Modifier.weight(1f),
                    )
                }
                Labeled("Reps") {
                    NumberStepper(
                        value = row.reps.toString(),
                        keyboardType = KeyboardType.Number,
                        parse = { it.toIntOrNull()?.takeIf { n -> n >= 0 } },
                        onValue = { vm.onRepsChange(row.key, it) },
                        onMinus = { vm.onRepsStep(row.key, -1) },
                        onPlus = { vm.onRepsStep(row.key, 1) },
                        modifier = Modifier.weight(1f),
                    )
                }
                Labeled("Weight (lb)") {
                    NumberStepper(
                        value = Weight.formatNumber(row.weight),
                        keyboardType = KeyboardType.Decimal,
                        parse = { it.toDoubleOrNull()?.takeIf { n -> n >= 0 } },
                        onValue = { vm.onWeightChange(row.key, it) },
                        onMinus = { vm.onWeightStep(row.key, -1) },
                        onPlus = { vm.onWeightStep(row.key, 1) },
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                Text(
                    if (row.kind == ExerciseKind.CARDIO) {
                        "Cardio · ${Cardio.formatTime(row.durationSec)}" +
                            (if (row.distance > 0.0) " · ${Cardio.formatDistanceWithUnit(row.distance)}" else "") +
                            (if (row.incline > 0.0) " · ${Cardio.formatInclineWithUnit(row.incline)}" else "")
                    } else if (row.kind == ExerciseKind.SWIM) {
                        "Swim · ${Swim.formatTarget(row.reps, row.yards, row.intervalSec)}"
                    } else {
                        "${row.sets} × ${row.reps} × ${Weight.format(row.weight)}"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun Labeled(label: String, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.width(96.dp), style = MaterialTheme.typography.bodyMedium)
        content()
    }
}

@Composable
private fun SmallButton(label: String, description: String, enabled: Boolean = true, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(40.dp).semantics { contentDescription = description },
        contentPadding = PaddingValues(0.dp),
    ) { Text(label, style = MaterialTheme.typography.titleMedium) }
}

@Composable
private fun Centered(padding: PaddingValues, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
        contentAlignment = Alignment.Center,
    ) { content() }
}
