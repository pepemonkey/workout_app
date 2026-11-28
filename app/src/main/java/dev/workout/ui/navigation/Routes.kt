package dev.workout.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object RoutinesRoute

@Serializable
data class SessionRoute(val sessionId: String)

@Serializable
data class FinishRoute(val sessionId: String)

@Serializable
data object HistoryRoute

@Serializable
data class HistoryDetailRoute(val sessionId: String)

/** [routineId] is null for a new routine. */
@Serializable
data class RoutineEditorRoute(val routineId: String? = null)
