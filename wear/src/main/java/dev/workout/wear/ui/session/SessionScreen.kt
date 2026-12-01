package dev.workout.wear.ui.session

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.ListHeader
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.SplitToggleChip
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.ToggleChipDefaults
import dev.workout.wear.ui.WatchText
import dev.workout.wear.ui.components.ScreenList

/**
 * One exercise at a time. The checkbox logs a set, tapping the row opens the editor, and
 * Previous/Next walk the session — the phone owns every value shown here.
 */
@Composable
fun SessionScreen(
    viewModel: SessionViewModel,
    onEditSet: (setId: String) -> Unit,
    onFinish: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val exercise = state.exercise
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
        if (exercise != null) {
            item(key = "exercise") {
                ListHeader { Text(exercise.name, style = MaterialTheme.typography.title3) }
            }
            item(key = "where") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text("${state.index + 1}/${state.count}", style = MaterialTheme.typography.caption2)
                    val target = WatchText.exerciseTarget(exercise)
                    if (target.isNotEmpty()) {
                        Text(target, style = MaterialTheme.typography.caption2)
                    }
                }
            }
            items(exercise.sets, key = { it.id }) { set ->
                SplitToggleChip(
                    checked = set.completed,
                    onCheckedChange = { checked -> viewModel.toggleSet(set.id, checked) },
                    label = { Text("Set ${set.setNumber}") },
                    secondaryLabel = { Text(WatchText.logged(set, exercise.kind), maxLines = 2) },
                    onClick = { onEditSet(set.id) },
                    toggleControl = {
                        Icon(
                            imageVector = ToggleChipDefaults.checkboxIcon(set.completed),
                            contentDescription = null,
                            modifier = Modifier.size(ToggleChipDefaults.IconSize),
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item(key = "previous") {
                if (state.hasPrevious) {
                    Chip(
                        label = { Text("Previous") },
                        onClick = viewModel::previous,
                        colors = ChipDefaults.secondaryChipColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            item(key = "next") {
                Chip(
                    label = { Text(if (state.isLast) "Finish" else "Next") },
                    onClick = if (state.isLast) onFinish else viewModel::next,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (!state.isLast) {
                // Ending early: the last exercise isn't the only way to be done with a session.
                // Secondary so "Next" stays the obvious action mid-session.
                item(key = "finish") {
                    Chip(
                        label = { Text("Finish") },
                        onClick = onFinish,
                        colors = ChipDefaults.secondaryChipColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
