package dev.workout.ui.routines

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.workout.ui.Formatters

@Composable
fun RoutinesDestination(
    viewModel: RoutinesViewModel,
    onOpenSession: (String) -> Unit,
    onOpenHistory: () -> Unit,
    /** Opens the routine editor; null creates a new routine. */
    onEditRoutine: (String?) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.openSessionId) {
        state.openSessionId?.let {
            onOpenSession(it)
            viewModel.onNavigated()
        }
    }
    RoutinesScreen(
        state = state,
        onRoutineClick = viewModel::onRoutineClick,
        onResumeClick = viewModel::onResumeClick,
        onOpenHistory = onOpenHistory,
        onEditRoutine = { onEditRoutine(it) },
        onNewRoutine = { onEditRoutine(null) },
        onResumeExisting = viewModel::onResumeExisting,
        onDiscardAndStart = viewModel::onDiscardAndStart,
        onDismissDialog = viewModel::onDismissDialog,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoutinesScreen(
    state: RoutinesUiState,
    onRoutineClick: (String) -> Unit,
    onResumeClick: () -> Unit,
    onOpenHistory: () -> Unit,
    onEditRoutine: (String) -> Unit,
    onNewRoutine: () -> Unit,
    onResumeExisting: () -> Unit,
    onDiscardAndStart: () -> Unit,
    onDismissDialog: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Workout") },
                actions = { TextButton(onClick = onOpenHistory) { Text("History") } },
            )
        },
    ) { padding ->
        if (state.loading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            state.resume?.let { resume ->
                item(key = "resume") {
                    Card(
                        onClick = onResumeClick,
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                        ),
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Text("Resume workout", style = MaterialTheme.typography.labelLarge)
                            Text(resume.routineName, style = MaterialTheme.typography.titleLarge)
                            Text(
                                "Started ${Formatters.dateTime(resume.startedAt, resume.zoneId)}",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
            items(state.routines, key = { it.id }) { routine ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !state.busy) { onRoutineClick(routine.id) },
                ) {
                    Row(
                        Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                            Text(routine.name, style = MaterialTheme.typography.titleLarge)
                            Text(
                                exerciseCountLabel(routine.exerciseCount),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                routine.lastDone,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(onClick = { onEditRoutine(routine.id) }) { Text("Edit") }
                        // Read-only: checked when the routine was finished this week (weeks start Sunday).
                        // The Box swallows taps so they don't reach the card and start a workout.
                        Box(
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .minimumInteractiveComponentSize()
                                .pointerInput(Unit) { detectTapGestures { } },
                            contentAlignment = Alignment.Center,
                        ) {
                            Checkbox(
                                checked = routine.doneThisWeek,
                                onCheckedChange = null,
                                modifier = Modifier.semantics {
                                    contentDescription = if (routine.doneThisWeek) {
                                        "Done this week"
                                    } else {
                                        "Not done this week"
                                    }
                                },
                            )
                        }
                    }
                }
            }
            if (state.routines.isEmpty()) {
                item(key = "empty") {
                    Text(
                        "No routines yet. Create one to get started.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
            }
            item(key = "new") {
                OutlinedButton(onClick = onNewRoutine, modifier = Modifier.fillMaxWidth()) {
                    Text("+ New routine")
                }
            }
        }
    }

    state.pendingStart?.let { pending ->
        AlertDialog(
            onDismissRequest = onDismissDialog,
            title = { Text("Workout in progress") },
            text = {
                Text(
                    "You have an unfinished ${state.resume?.routineName ?: ""} workout. " +
                        "Resume it, or discard it and start ${pending.routineName}?",
                )
            },
            confirmButton = { TextButton(onClick = onResumeExisting) { Text("Resume") } },
            dismissButton = {
                TextButton(onClick = onDiscardAndStart) { Text("Discard and start new") }
            },
        )
    }
}

private fun exerciseCountLabel(count: Int): String =
    if (count == 1) "1 exercise" else "$count exercises"
