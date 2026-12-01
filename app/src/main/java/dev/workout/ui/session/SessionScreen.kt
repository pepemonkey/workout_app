package dev.workout.ui.session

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
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.workout.domain.model.Cardio
import dev.workout.domain.model.ExerciseKind
import dev.workout.domain.model.LoggedField
import dev.workout.domain.model.SessionExercise
import dev.workout.domain.model.SessionSet
import dev.workout.domain.model.Weight
import dev.workout.ui.components.NumberStepper
import dev.workout.ui.SetText

@Composable
fun SessionDestination(
    viewModel: SessionViewModel,
    onOpenFinish: () -> Unit,
    onExitToRoutines: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.openFinish, state.exitToRoutines) {
        when {
            state.exitToRoutines -> {
                viewModel.onNavigated()
                onExitToRoutines()
            }
            state.openFinish -> {
                viewModel.onNavigated()
                onOpenFinish()
            }
        }
    }
    // Remembered so the same instance reaches every exercise card and they can skip recomposition.
    val actions = remember(viewModel) {
        SessionActions(
            onRepsChange = viewModel::onRepsChange,
            onRepsStep = viewModel::onRepsStep,
            onWeightChange = viewModel::onWeightChange,
            onWeightStep = viewModel::onWeightStep,
            onClear = viewModel::onClear,
            onDurationChange = viewModel::onDurationChange,
            onDurationStep = viewModel::onDurationStep,
            onDistanceChange = viewModel::onDistanceChange,
            onDistanceStep = viewModel::onDistanceStep,
            onInclineChange = viewModel::onInclineChange,
            onInclineStep = viewModel::onInclineStep,
            onIntervalChange = viewModel::onIntervalChange,
            onIntervalStep = viewModel::onIntervalStep,
            onCheckedChange = viewModel::onCheckedChange,
            onAddSet = viewModel::onAddSet,
            onRemoveSet = viewModel::onRemoveSet,
            onFinish = viewModel::onFinishClick,
            onDiscard = viewModel::onDiscardClick,
            onDiscardConfirm = viewModel::onDiscardConfirm,
            onDiscardDismiss = viewModel::onDiscardDismiss,
        )
    }
    SessionScreen(state = state, actions = actions)
}

class SessionActions(
    val onRepsChange: (setId: String, reps: Int) -> Unit,
    val onRepsStep: (setId: String, delta: Int) -> Unit,
    val onWeightChange: (setId: String, weight: Double) -> Unit,
    val onWeightStep: (setId: String, steps: Int) -> Unit,
    val onClear: (setId: String, field: LoggedField) -> Unit,
    val onDurationChange: (setId: String, durationSec: Int) -> Unit,
    val onDurationStep: (setId: String, steps: Int) -> Unit,
    val onDistanceChange: (setId: String, distance: Double) -> Unit,
    val onDistanceStep: (setId: String, steps: Int) -> Unit,
    val onInclineChange: (setId: String, incline: Double) -> Unit,
    val onInclineStep: (setId: String, steps: Int) -> Unit,
    val onIntervalChange: (setId: String, intervalSec: Int) -> Unit,
    val onIntervalStep: (setId: String, steps: Int) -> Unit,
    val onCheckedChange: (setId: String, checked: Boolean) -> Unit,
    val onAddSet: (sessionExerciseId: String) -> Unit,
    val onRemoveSet: (setId: String) -> Unit,
    val onFinish: () -> Unit,
    val onDiscard: () -> Unit,
    val onDiscardConfirm: () -> Unit,
    val onDiscardDismiss: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionScreen(state: SessionUiState, actions: SessionActions) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.routineName) },
                actions = { TextButton(onClick = actions.onDiscard) { Text("Discard") } },
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Button(
                    onClick = actions.onFinish,
                    enabled = !state.loading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) { Text("Finish") }
            }
        },
    ) { padding ->
        if (state.loading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().consumeWindowInsets(padding).imePadding(),
            contentPadding = PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(state.exercises, key = { it.id }) { exercise ->
                ExerciseCard(exercise, actions)
            }
        }
    }

    if (state.showDiscardConfirm) {
        AlertDialog(
            onDismissRequest = actions.onDiscardDismiss,
            title = { Text("Discard workout?") },
            text = { Text("This workout won't be saved to History. Your targets stay the same.") },
            confirmButton = { TextButton(onClick = actions.onDiscardConfirm) { Text("Discard") } },
            dismissButton = { TextButton(onClick = actions.onDiscardDismiss) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ExerciseCard(exercise: SessionExercise, actions: SessionActions) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = if (exercise.isDone) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        } else {
            CardDefaults.cardColors()
        },
    ) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    exercise.exerciseName,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                if (exercise.isDone) {
                    Text(
                        "✓ Done",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            // When every set has the same target it's shown once here, not on each row.
            val sharedTarget = SetText.sharedTargetLabel(exercise)
            if (exercise.kind == ExerciseKind.CARDIO) {
                exercise.sets.forEach { set -> CardioEntry(set, actions) }
            } else if (exercise.kind == ExerciseKind.SWIM) {
                exercise.sets.forEach { set -> SwimEntry(set, actions) }
            } else {
                sharedTarget?.let { TargetLine(it) }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, start = 8.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HeaderText(if (sharedTarget == null) "Set · target" else "Set", Modifier.width(SET_COLUMN))
                    HeaderText("Did reps", Modifier.weight(1f))
                    HeaderText("Did lb", Modifier.weight(1.2f))
                    Box(Modifier.width(80.dp))
                }
                exercise.sets.forEach { set -> SetRow(set, showTarget = sharedTarget == null, actions) }
                TextButton(onClick = { actions.onAddSet(exercise.id) }) { Text("+ Add set") }
            }
        }
    }
}

@Composable
private fun HeaderText(text: String, modifier: Modifier) {
    Text(
        text,
        modifier = modifier,
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun TargetLine(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.padding(horizontal = 8.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** [showTarget] is false when the exercise's shared target is already shown above the rows. */
@Composable
private fun SetRow(set: SessionSet, showTarget: Boolean, actions: SessionActions) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(SET_COLUMN), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${set.setNumber}", style = MaterialTheme.typography.bodyLarge)
            if (showTarget) {
                Text(
                    SetText.target(set),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        NumberStepper(
            value = set.reps?.toString().orEmpty(),
            keyboardType = KeyboardType.Number,
            parse = { it.toIntOrNull()?.takeIf { n -> n >= 0 } },
            onValue = { actions.onRepsChange(set.id, it) },
            onMinus = { actions.onRepsStep(set.id, -1) },
            onPlus = { actions.onRepsStep(set.id, 1) },
            modifier = Modifier.weight(1f),
            placeholder = set.targetReps.toString(),
            onClear = { actions.onClear(set.id, LoggedField.REPS) },
        )
        NumberStepper(
            value = set.weight?.let(Weight::formatNumber).orEmpty(),
            keyboardType = KeyboardType.Decimal,
            parse = { it.toDoubleOrNull()?.takeIf { n -> n >= 0 } },
            onValue = { actions.onWeightChange(set.id, it) },
            onMinus = { actions.onWeightStep(set.id, -1) },
            onPlus = { actions.onWeightStep(set.id, 1) },
            modifier = Modifier.weight(1.2f),
            placeholder = Weight.formatNumber(set.targetWeight),
            onClear = { actions.onClear(set.id, LoggedField.WEIGHT) },
        )
        Checkbox(
            checked = set.completed,
            onCheckedChange = { actions.onCheckedChange(set.id, it) },
            modifier = Modifier.size(40.dp),
        )
        TextButton(
            onClick = { actions.onRemoveSet(set.id) },
            modifier = Modifier.size(40.dp).semantics { contentDescription = "Remove set ${set.setNumber}" },
            contentPadding = PaddingValues(0.dp),
        ) { Text("✕") }
    }
}

/**
 * The single entry of a cardio exercise: its target and checkbox, then one labeled row each for the
 * time, distance and incline done. No add or remove.
 */
@Composable
private fun CardioEntry(set: SessionSet, actions: SessionActions) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TargetLine("Target: ${SetText.target(set, ExerciseKind.CARDIO)}", Modifier.weight(1f))
        Checkbox(
            checked = set.completed,
            onCheckedChange = { actions.onCheckedChange(set.id, it) },
            modifier = Modifier.size(40.dp).semantics { contentDescription = "Done" },
        )
    }
    CardioField("Did time") {
        NumberStepper(
            value = set.durationSec?.let(Cardio::formatTimeField).orEmpty(),
            keyboardType = KeyboardType.Ascii,
            parse = Cardio::parseTime,
            onValue = { actions.onDurationChange(set.id, it) },
            onMinus = { actions.onDurationStep(set.id, -1) },
            onPlus = { actions.onDurationStep(set.id, 1) },
            modifier = Modifier.weight(1f),
            placeholder = Cardio.formatTimeField(set.targetDurationSec),
            onClear = { actions.onClear(set.id, LoggedField.DURATION) },
        )
    }
    CardioField("Did mi") {
        NumberStepper(
            value = set.distance?.let(Cardio::formatDistance).orEmpty(),
            keyboardType = KeyboardType.Decimal,
            parse = { it.toDoubleOrNull()?.takeIf { n -> n >= 0 } },
            onValue = { actions.onDistanceChange(set.id, it) },
            onMinus = { actions.onDistanceStep(set.id, -1) },
            onPlus = { actions.onDistanceStep(set.id, 1) },
            modifier = Modifier.weight(1f),
            placeholder = Cardio.formatDistance(set.targetDistance),
            onClear = { actions.onClear(set.id, LoggedField.DISTANCE) },
        )
    }
    CardioField("Did incline %") {
        NumberStepper(
            value = set.incline?.let(Cardio::formatIncline).orEmpty(),
            keyboardType = KeyboardType.Decimal,
            parse = { it.toDoubleOrNull()?.takeIf { n -> n >= 0 } },
            onValue = { actions.onInclineChange(set.id, it) },
            onMinus = { actions.onInclineStep(set.id, -1) },
            onPlus = { actions.onInclineStep(set.id, 1) },
            modifier = Modifier.weight(1f),
            placeholder = Cardio.formatIncline(set.targetIncline),
            onClear = { actions.onClear(set.id, LoggedField.INCLINE) },
        )
    }
}

/**
 * The single entry of a swim exercise: its target and checkbox, then one labeled row each for the
 * count and interval done. No add or remove. The interval is typed like cardio time ("1:40" or "2").
 */
@Composable
private fun SwimEntry(set: SessionSet, actions: SessionActions) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TargetLine("Target: ${SetText.target(set, ExerciseKind.SWIM)}", Modifier.weight(1f))
        Checkbox(
            checked = set.completed,
            onCheckedChange = { actions.onCheckedChange(set.id, it) },
            modifier = Modifier.size(40.dp).semantics { contentDescription = "Done" },
        )
    }
    CardioField("Did count") {
        NumberStepper(
            value = set.reps?.toString().orEmpty(),
            keyboardType = KeyboardType.Number,
            parse = { it.toIntOrNull()?.takeIf { n -> n >= 0 } },
            onValue = { actions.onRepsChange(set.id, it) },
            onMinus = { actions.onRepsStep(set.id, -1) },
            onPlus = { actions.onRepsStep(set.id, 1) },
            modifier = Modifier.weight(1f),
            placeholder = set.targetReps.toString(),
            onClear = { actions.onClear(set.id, LoggedField.REPS) },
        )
    }
    CardioField("Did interval") {
        NumberStepper(
            value = set.intervalSec?.let(Cardio::formatTimeField).orEmpty(),
            keyboardType = KeyboardType.Ascii,
            parse = Cardio::parseTime,
            onValue = { actions.onIntervalChange(set.id, it) },
            onMinus = { actions.onIntervalStep(set.id, -1) },
            onPlus = { actions.onIntervalStep(set.id, 1) },
            modifier = Modifier.weight(1f),
            placeholder = Cardio.formatTimeField(set.targetIntervalSec),
            onClear = { actions.onClear(set.id, LoggedField.INTERVAL) },
        )
    }
}

/**
 * A labeled stepper row inside a cardio or swim entry: [label] in the left column, the field in the
 * rest of the row.
 */
@Composable
private fun CardioField(label: String, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            modifier = Modifier.width(CARDIO_LABEL_COLUMN),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        content()
    }
}

private val SET_COLUMN = 56.dp
private val CARDIO_LABEL_COLUMN = 96.dp
