package dev.workout.wear.ui.finish

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ListHeader
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import dev.workout.domain.model.Cardio
import dev.workout.domain.model.ExerciseKind
import dev.workout.domain.model.Swim
import dev.workout.domain.model.Weight
import dev.workout.wear.ui.components.ScreenList
import dev.workout.wear.ui.components.StepperRow

/**
 * Next time's targets, prefilled from what was logged. Steppers stay on the watch until Save sends
 * the whole list, so a lost send costs one retry instead of writing half the targets.
 */
@Composable
fun FinishScreen(viewModel: FinishViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ScreenList {
        item(key = "header") {
            ListHeader { Text("Next time", style = MaterialTheme.typography.title3) }
        }
        if (state.loading) {
            item(key = "loading") {
                Text("Connecting…", style = MaterialTheme.typography.body2)
            }
        }
        state.error?.let { message ->
            item(key = "error") {
                Text(message, style = MaterialTheme.typography.body2, color = MaterialTheme.colors.error)
            }
        }
        items(state.items, key = { it.exerciseId }) { next ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(next.name, style = MaterialTheme.typography.title3)
                when (next.kind) {
                    ExerciseKind.WEIGHTS -> {
                        StepperRow(
                            label = "Sets",
                            value = next.sets.toString(),
                            onMinus = { viewModel.stepSets(next.exerciseId, -1) },
                            onPlus = { viewModel.stepSets(next.exerciseId, 1) },
                        )
                        StepperRow(
                            label = "Reps",
                            value = next.reps.toString(),
                            onMinus = { viewModel.stepReps(next.exerciseId, -1) },
                            onPlus = { viewModel.stepReps(next.exerciseId, 1) },
                        )
                        StepperRow(
                            label = "Weight",
                            value = Weight.format(next.weight),
                            onMinus = { viewModel.stepWeight(next.exerciseId, -1) },
                            onPlus = { viewModel.stepWeight(next.exerciseId, 1) },
                        )
                    }

                    ExerciseKind.CARDIO -> {
                        StepperRow(
                            label = "Time",
                            value = Cardio.formatTime(next.durationSec),
                            onMinus = { viewModel.stepDuration(next.exerciseId, -1) },
                            onPlus = { viewModel.stepDuration(next.exerciseId, 1) },
                        )
                        StepperRow(
                            label = "Distance",
                            value = Cardio.formatDistanceWithUnit(next.distance),
                            onMinus = { viewModel.stepDistance(next.exerciseId, -1) },
                            onPlus = { viewModel.stepDistance(next.exerciseId, 1) },
                        )
                        StepperRow(
                            label = "Incline",
                            value = "${Cardio.formatIncline(next.incline)}%",
                            onMinus = { viewModel.stepIncline(next.exerciseId, -1) },
                            onPlus = { viewModel.stepIncline(next.exerciseId, 1) },
                        )
                    }

                    ExerciseKind.SWIM -> {
                        StepperRow(
                            label = "Count",
                            value = next.reps.toString(),
                            onMinus = { viewModel.stepReps(next.exerciseId, -1) },
                            onPlus = { viewModel.stepReps(next.exerciseId, 1) },
                        )
                        StepperRow(
                            label = "Yards",
                            value = Swim.formatYardsWithUnit(next.yards),
                            onMinus = { viewModel.stepYards(next.exerciseId, -1) },
                            onPlus = { viewModel.stepYards(next.exerciseId, 1) },
                        )
                        StepperRow(
                            label = "Interval",
                            value = Swim.formatInterval(next.intervalSec),
                            onMinus = { viewModel.stepInterval(next.exerciseId, -1) },
                            onPlus = { viewModel.stepInterval(next.exerciseId, 1) },
                        )
                    }
                }
            }
        }
        item(key = "save") {
            Chip(
                onClick = viewModel::save,
                label = { Text(if (state.saving) "Saving…" else "Save") },
                enabled = !state.saving,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item(key = "discard") {
            Chip(
                onClick = viewModel::discard,
                label = {
                    Text(if (state.confirmDiscard) "Tap again to discard" else "Discard")
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
