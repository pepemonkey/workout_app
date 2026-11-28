package dev.workout.ui.session

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.workout.domain.model.SessionExercise
import dev.workout.domain.model.SessionSet
import dev.workout.domain.model.Weight

@Composable
fun SessionRoute(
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
    SessionScreen(
        state = state,
        actions = SessionActions(
            onRepsChange = viewModel::onRepsChange,
            onRepsStep = viewModel::onRepsStep,
            onWeightChange = viewModel::onWeightChange,
            onWeightStep = viewModel::onWeightStep,
            onCheckedChange = viewModel::onCheckedChange,
            onAddSet = viewModel::onAddSet,
            onRemoveSet = viewModel::onRemoveSet,
            onFinish = viewModel::onFinishClick,
            onDiscard = viewModel::onDiscardClick,
            onDiscardConfirm = viewModel::onDiscardConfirm,
            onDiscardDismiss = viewModel::onDiscardDismiss,
        ),
    )
}

class SessionActions(
    val onRepsChange: (setId: String, reps: Int) -> Unit,
    val onRepsStep: (setId: String, delta: Int) -> Unit,
    val onWeightChange: (setId: String, weight: Double) -> Unit,
    val onWeightStep: (setId: String, steps: Int) -> Unit,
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
            modifier = Modifier.fillMaxSize().imePadding(),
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
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, start = 8.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeaderText("Set", Modifier.width(28.dp))
                HeaderText("Reps", Modifier.weight(1f))
                HeaderText("lb", Modifier.weight(1.2f))
                Box(Modifier.width(80.dp))
            }
            exercise.sets.forEach { set -> SetRow(set, actions) }
            TextButton(onClick = { actions.onAddSet(exercise.id) }) { Text("+ Add set") }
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
private fun SetRow(set: SessionSet, actions: SessionActions) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "${set.setNumber}",
            modifier = Modifier.width(28.dp),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyLarge,
        )
        Stepper(
            value = set.reps.toString(),
            keyboardType = KeyboardType.Number,
            parse = { it.toIntOrNull()?.takeIf { n -> n >= 0 } },
            onValue = { actions.onRepsChange(set.id, it) },
            onMinus = { actions.onRepsStep(set.id, -1) },
            onPlus = { actions.onRepsStep(set.id, 1) },
            modifier = Modifier.weight(1f),
        )
        Stepper(
            value = Weight.formatNumber(set.weight),
            keyboardType = KeyboardType.Decimal,
            parse = { it.toDoubleOrNull()?.takeIf { n -> n >= 0 } },
            onValue = { actions.onWeightChange(set.id, it) },
            onMinus = { actions.onWeightStep(set.id, -1) },
            onPlus = { actions.onWeightStep(set.id, 1) },
            modifier = Modifier.weight(1.2f),
        )
        Checkbox(
            checked = set.completed,
            onCheckedChange = { actions.onCheckedChange(set.id, it) },
            modifier = Modifier.size(40.dp),
        )
        TextButton(
            onClick = { actions.onRemoveSet(set.id) },
            modifier = Modifier.size(40.dp),
            contentPadding = PaddingValues(0.dp),
        ) { Text("✕") }
    }
}

/**
 * A number field with −/+ buttons. The text being typed is kept locally; every value that parses
 * is saved right away, and the field resets to the stored value when that changes or on focus loss.
 */
@Composable
private fun <T> Stepper(
    value: String,
    keyboardType: KeyboardType,
    parse: (String) -> T?,
    onValue: (T) -> Unit,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var text by remember(value) { mutableStateOf(value) }
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        StepButton("−", onMinus)
        BasicTextField(
            value = text,
            onValueChange = { new ->
                text = new
                parse(new)?.let(onValue)
            },
            singleLine = true,
            textStyle = TextStyle(
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = MaterialTheme.typography.bodyLarge.fontSize,
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Done),
            modifier = Modifier
                .weight(1f)
                .height(36.dp)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp))
                .padding(top = 7.dp)
                .onFocusChanged { if (!it.isFocused) text = value },
        )
        StepButton("+", onPlus)
    }
}

@Composable
private fun StepButton(label: String, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.size(32.dp),
        contentPadding = PaddingValues(0.dp),
    ) { Text(label, style = MaterialTheme.typography.titleMedium) }
}
