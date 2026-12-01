package dev.workout.ui.finish

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.workout.domain.model.Cardio
import dev.workout.domain.model.ExerciseKind
import dev.workout.domain.model.Weight
import dev.workout.ui.SetText
import dev.workout.ui.components.NumberStepper

@Composable
fun FinishDestination(
    viewModel: FinishViewModel,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    onExitToRoutines: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved, state.exitToRoutines) {
        when {
            state.saved -> {
                viewModel.onNavigated()
                onSaved()
            }
            state.exitToRoutines -> {
                viewModel.onNavigated()
                onExitToRoutines()
            }
        }
    }
    FinishScreen(
        state = state,
        onBack = onBack,
        onSetsChange = viewModel::onSetsChange,
        onSetsStep = viewModel::onSetsStep,
        onRepsChange = viewModel::onRepsChange,
        onRepsStep = viewModel::onRepsStep,
        onWeightChange = viewModel::onWeightChange,
        onWeightStep = viewModel::onWeightStep,
        onDurationChange = viewModel::onDurationChange,
        onDurationStep = viewModel::onDurationStep,
        onDistanceChange = viewModel::onDistanceChange,
        onDistanceStep = viewModel::onDistanceStep,
        onInclineChange = viewModel::onInclineChange,
        onInclineStep = viewModel::onInclineStep,
        onYardsChange = viewModel::onYardsChange,
        onYardsStep = viewModel::onYardsStep,
        onIntervalChange = viewModel::onIntervalChange,
        onIntervalStep = viewModel::onIntervalStep,
        onNotesChange = viewModel::onNotesChange,
        onSave = viewModel::onSave,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinishScreen(
    state: FinishUiState,
    onBack: () -> Unit,
    onSetsChange: (String, Int) -> Unit,
    onSetsStep: (String, Int) -> Unit,
    onRepsChange: (String, Int) -> Unit,
    onRepsStep: (String, Int) -> Unit,
    onWeightChange: (String, Double) -> Unit,
    onWeightStep: (String, Int) -> Unit,
    onDurationChange: (String, Int) -> Unit,
    onDurationStep: (String, Int) -> Unit,
    onDistanceChange: (String, Double) -> Unit,
    onDistanceStep: (String, Int) -> Unit,
    onInclineChange: (String, Double) -> Unit,
    onInclineStep: (String, Int) -> Unit,
    onYardsChange: (String, Int) -> Unit,
    onYardsStep: (String, Int) -> Unit,
    onIntervalChange: (String, Int) -> Unit,
    onIntervalStep: (String, Int) -> Unit,
    onNotesChange: (String) -> Unit,
    onSave: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Finish ${state.routineName}") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Back") } },
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp)) {
                    state.error?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(bottom = 8.dp))
                    }
                    Button(
                        onClick = onSave,
                        enabled = !state.loading && !state.saving,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(if (state.saving) "Saving…" else "Save") }
                }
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
            items(state.items, key = { it.exerciseId }) { item ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(item.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (item.kind == ExerciseKind.CARDIO || item.kind == ExerciseKind.SWIM) {
                                if (item.checkedSets > 0) "Checked" else "Not checked"
                            } else {
                                "${item.checkedSets} of ${item.totalSets} sets checked"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            "Did: " + item.logged.joinToString(", ") { SetText.did(it, item.kind) }.ifEmpty { "—" },
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        Text(
                            "Next time",
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        if (item.kind == ExerciseKind.CARDIO) {
                            CardioNextTime(
                                item,
                                onDurationChange,
                                onDurationStep,
                                onDistanceChange,
                                onDistanceStep,
                                onInclineChange,
                                onInclineStep,
                            )
                        } else if (item.kind == ExerciseKind.SWIM) {
                            SwimNextTime(
                                item,
                                onRepsChange,
                                onRepsStep,
                                onYardsChange,
                                onYardsStep,
                                onIntervalChange,
                                onIntervalStep,
                            )
                        } else {
                            LabeledStepper("Sets") {
                                NumberStepper(
                                    value = item.sets.toString(),
                                    keyboardType = KeyboardType.Number,
                                    parse = { it.toIntOrNull()?.takeIf { n -> n >= FinishViewModel.MIN_SETS } },
                                    onValue = { onSetsChange(item.exerciseId, it) },
                                    onMinus = { onSetsStep(item.exerciseId, -1) },
                                    onPlus = { onSetsStep(item.exerciseId, 1) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            LabeledStepper("Reps") {
                                NumberStepper(
                                    value = item.reps.toString(),
                                    keyboardType = KeyboardType.Number,
                                    parse = { it.toIntOrNull()?.takeIf { n -> n >= 0 } },
                                    onValue = { onRepsChange(item.exerciseId, it) },
                                    onMinus = { onRepsStep(item.exerciseId, -1) },
                                    onPlus = { onRepsStep(item.exerciseId, 1) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            LabeledStepper("Weight (lb)") {
                                NumberStepper(
                                    value = Weight.formatNumber(item.weight),
                                    keyboardType = KeyboardType.Decimal,
                                    parse = { it.toDoubleOrNull()?.takeIf { n -> n >= 0 } },
                                    onValue = { onWeightChange(item.exerciseId, it) },
                                    onMinus = { onWeightStep(item.exerciseId, -1) },
                                    onPlus = { onWeightStep(item.exerciseId, 1) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
            item(key = "notes") {
                OutlinedTextField(
                    value = state.notes,
                    onValueChange = onNotesChange,
                    label = { Text("Notes (optional)") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun LabeledStepper(label: String, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.width(96.dp), style = MaterialTheme.typography.bodyMedium)
        content()
    }
}

@Composable
private fun CardioNextTime(
    item: FinishItem,
    onDurationChange: (String, Int) -> Unit,
    onDurationStep: (String, Int) -> Unit,
    onDistanceChange: (String, Double) -> Unit,
    onDistanceStep: (String, Int) -> Unit,
    onInclineChange: (String, Double) -> Unit,
    onInclineStep: (String, Int) -> Unit,
) {
    LabeledStepper("Time (min)") {
        NumberStepper(
            value = Cardio.formatTimeField(item.durationSec),
            keyboardType = KeyboardType.Ascii,
            parse = Cardio::parseTime,
            onValue = { onDurationChange(item.exerciseId, it) },
            onMinus = { onDurationStep(item.exerciseId, -1) },
            onPlus = { onDurationStep(item.exerciseId, 1) },
            modifier = Modifier.weight(1f),
        )
    }
    LabeledStepper("Distance (mi)") {
        NumberStepper(
            value = Cardio.formatDistance(item.distance),
            keyboardType = KeyboardType.Decimal,
            parse = { it.toDoubleOrNull()?.takeIf { n -> n >= 0 } },
            onValue = { onDistanceChange(item.exerciseId, it) },
            onMinus = { onDistanceStep(item.exerciseId, -1) },
            onPlus = { onDistanceStep(item.exerciseId, 1) },
            modifier = Modifier.weight(1f),
        )
    }
    LabeledStepper("Incline (%)") {
        NumberStepper(
            value = Cardio.formatIncline(item.incline),
            keyboardType = KeyboardType.Decimal,
            parse = { it.toDoubleOrNull()?.takeIf { n -> n >= 0 } },
            onValue = { onInclineChange(item.exerciseId, it) },
            onMinus = { onInclineStep(item.exerciseId, -1) },
            onPlus = { onInclineStep(item.exerciseId, 1) },
            modifier = Modifier.weight(1f),
        )
    }
}

/** A swim exercise's "Next time": count, yards per rep and interval. Count is stored in reps. */
@Composable
private fun SwimNextTime(
    item: FinishItem,
    onRepsChange: (String, Int) -> Unit,
    onRepsStep: (String, Int) -> Unit,
    onYardsChange: (String, Int) -> Unit,
    onYardsStep: (String, Int) -> Unit,
    onIntervalChange: (String, Int) -> Unit,
    onIntervalStep: (String, Int) -> Unit,
) {
    LabeledStepper("Count") {
        NumberStepper(
            value = item.reps.toString(),
            keyboardType = KeyboardType.Number,
            parse = { it.toIntOrNull()?.takeIf { n -> n >= 0 } },
            onValue = { onRepsChange(item.exerciseId, it) },
            onMinus = { onRepsStep(item.exerciseId, -1) },
            onPlus = { onRepsStep(item.exerciseId, 1) },
            modifier = Modifier.weight(1f),
        )
    }
    LabeledStepper("Yards") {
        NumberStepper(
            value = item.yards.toString(),
            keyboardType = KeyboardType.Number,
            parse = { it.toIntOrNull()?.takeIf { n -> n >= 0 } },
            onValue = { onYardsChange(item.exerciseId, it) },
            onMinus = { onYardsStep(item.exerciseId, -1) },
            onPlus = { onYardsStep(item.exerciseId, 1) },
            modifier = Modifier.weight(1f),
        )
    }
    LabeledStepper("Interval") {
        NumberStepper(
            value = Cardio.formatTimeField(item.intervalSec),
            keyboardType = KeyboardType.Ascii,
            parse = Cardio::parseTime,
            onValue = { onIntervalChange(item.exerciseId, it) },
            onMinus = { onIntervalStep(item.exerciseId, -1) },
            onPlus = { onIntervalStep(item.exerciseId, 1) },
            modifier = Modifier.weight(1f),
        )
    }
}
