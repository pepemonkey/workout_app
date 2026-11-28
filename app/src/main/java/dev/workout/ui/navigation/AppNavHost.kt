package dev.workout.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import dev.workout.App
import dev.workout.AppContainer
import dev.workout.ui.PlaceholderScreen
import dev.workout.ui.routines.RoutinesRoute
import dev.workout.ui.routines.RoutinesViewModel
import dev.workout.ui.session.SessionRoute
import dev.workout.ui.session.SessionViewModel

@Composable
private fun appContainer(): AppContainer = (LocalContext.current.applicationContext as App).container

@Composable
fun AppNavHost() {
    val navController = rememberNavController()
    val container = appContainer()
    NavHost(navController = navController, startDestination = RoutinesRoute) {
        composable<RoutinesRoute> {
            RoutinesRoute(
                viewModel = viewModel(factory = RoutinesViewModel.factory(container)),
                onOpenSession = { id ->
                    navController.navigate(SessionRoute(id)) { launchSingleTop = true }
                },
                onOpenHistory = { navController.navigate(HistoryRoute) { launchSingleTop = true } },
            )
        }
        composable<SessionRoute> { entry ->
            val route = entry.toRoute<SessionRoute>()
            SessionRoute(
                viewModel = viewModel(factory = SessionViewModel.factory(container, route.sessionId)),
                onOpenFinish = {
                    navController.navigate(FinishRoute(route.sessionId)) { launchSingleTop = true }
                },
                onExitToRoutines = { navController.popBackStack(RoutinesRoute, inclusive = false) },
            )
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
