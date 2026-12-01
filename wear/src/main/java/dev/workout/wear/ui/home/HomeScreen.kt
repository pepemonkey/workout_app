package dev.workout.wear.ui.home

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.CompactChip
import androidx.wear.compose.material.ListHeader
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import dev.workout.wear.ui.components.ScreenList

/**
 * The routine list, exactly as the phone published it. Tapping one asks the phone to start the
 * session; the Session screen opens when the published state grows a session.
 *
 * While a session is already in progress the list is replaced by Resume — the phone rejects a second
 * start — so swiping back from Session never strands the workout.
 */
@Composable
fun HomeScreen(viewModel: HomeViewModel, onResume: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val inProgress = state.inProgressRoutineName
    ScreenList {
        item(key = "header") {
            ListHeader { Text("Workouts", style = MaterialTheme.typography.title3) }
        }
        if (inProgress != null) {
            item(key = "resume") {
                Chip(
                    label = { Text("Resume") },
                    secondaryLabel = { Text(inProgress, maxLines = 2) },
                    onClick = onResume,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item(key = "inProgress") {
                Text(
                    "Finish or discard it to start another",
                    style = MaterialTheme.typography.caption2,
                )
            }
        }
        if (state.loading) {
            item(key = "loading") {
                Text("Connecting to phone…", style = MaterialTheme.typography.body2)
            }
        }
        state.error?.let { message ->
            item(key = "error") {
                Text(message, style = MaterialTheme.typography.body2, color = MaterialTheme.colors.error)
            }
            item(key = "retry") {
                CompactChip(
                    onClick = viewModel::refresh,
                    label = { Text("Retry") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (inProgress == null) {
            items(state.routines, key = { it.id }) { routine ->
                Chip(
                    onClick = { viewModel.start(routine.id) },
                    label = { Text(routine.name, maxLines = 2) },
                    secondaryLabel = { Text("${routine.exerciseCount} exercises") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (!state.loading && state.routines.isEmpty()) {
                item(key = "empty") {
                    Text("No routines on phone", style = MaterialTheme.typography.body2)
                }
            }
        }
    }
}
