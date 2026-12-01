package dev.workout.wear.ui.seteditor

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
 * Steps one set. Every tap is sent to the phone as the new absolute value, so "Done" only has to
 * check the set. The editor closes itself once the send went through, and when the phone no longer
 * has this set.
 */
@Composable
fun SetEditorScreen(viewModel: SetEditorViewModel, onClose: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.closed) {
        if (state.closed) onClose()
    }
    LaunchedEffect(state.missing) {
        if (state.missing) onClose()
    }
    ScreenList {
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
        if (!state.loading && !state.missing) {
            item(key = "header") {
                ListHeader {
                    Text(
                        "${state.exerciseName} · Set ${state.setNumber}",
                        style = MaterialTheme.typography.title3,
                        maxLines = 3,
                    )
                }
            }
            when (state.kind) {
                ExerciseKind.WEIGHTS -> {
                    item(key = "reps") {
                        StepperRow(
                            label = "Reps",
                            value = state.reps.toString(),
                            onMinus = { viewModel.stepReps(-1) },
                            onPlus = { viewModel.stepReps(1) },
                        )
                    }
                    item(key = "weight") {
                        StepperRow(
                            label = "Weight",
                            value = Weight.format(state.weight),
                            onMinus = { viewModel.stepWeight(-1) },
                            onPlus = { viewModel.stepWeight(1) },
                        )
                    }
                }

                ExerciseKind.CARDIO -> {
                    item(key = "time") {
                        StepperRow(
                            label = "Time",
                            value = Cardio.formatTime(state.durationSec),
                            onMinus = { viewModel.stepDuration(-1) },
                            onPlus = { viewModel.stepDuration(1) },
                        )
                    }
                    item(key = "distance") {
                        StepperRow(
                            label = "Distance",
                            value = Cardio.formatDistanceWithUnit(state.distance),
                            onMinus = { viewModel.stepDistance(-1) },
                            onPlus = { viewModel.stepDistance(1) },
                        )
                    }
                    item(key = "incline") {
                        StepperRow(
                            label = "Incline",
                            value = "${Cardio.formatIncline(state.incline)}%",
                            onMinus = { viewModel.stepIncline(-1) },
                            onPlus = { viewModel.stepIncline(1) },
                        )
                    }
                }

                ExerciseKind.SWIM -> {
                    item(key = "count") {
                        StepperRow(
                            label = "Count",
                            value = state.reps.toString(),
                            onMinus = { viewModel.stepReps(-1) },
                            onPlus = { viewModel.stepReps(1) },
                        )
                    }
                    item(key = "interval") {
                        StepperRow(
                            label = "Interval",
                            value = Swim.formatInterval(state.intervalSec),
                            onMinus = { viewModel.stepInterval(-1) },
                            onPlus = { viewModel.stepInterval(1) },
                        )
                    }
                }
            }
            item(key = "done") {
                Chip(
                    onClick = viewModel::done,
                    label = { Text("Done") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
