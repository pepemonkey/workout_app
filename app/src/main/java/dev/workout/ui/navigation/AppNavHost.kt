package dev.workout.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import dev.workout.ui.PlaceholderScreen

@Composable
fun AppNavHost() {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = RoutinesRoute) {
        composable<RoutinesRoute> {
            PlaceholderScreen(title = "Routines")
        }
        composable<SessionRoute> { entry ->
            PlaceholderScreen(title = "Session ${entry.toRoute<SessionRoute>().sessionId}")
        }
        composable<FinishRoute> { entry ->
            PlaceholderScreen(title = "Finish ${entry.toRoute<FinishRoute>().sessionId}")
        }
        composable<HistoryRoute> {
            PlaceholderScreen(title = "History")
        }
        composable<HistoryDetailRoute> { entry ->
            PlaceholderScreen(title = "Session ${entry.toRoute<HistoryDetailRoute>().sessionId}")
        }
    }
}
