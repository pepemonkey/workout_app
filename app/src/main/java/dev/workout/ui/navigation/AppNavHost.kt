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
import dev.workout.ui.editor.RoutineEditorDestination
import dev.workout.ui.editor.RoutineEditorViewModel
import dev.workout.ui.history.HistoryDestination
import dev.workout.ui.history.HistoryDetailDestination
import dev.workout.ui.history.HistoryDetailViewModel
import dev.workout.ui.history.HistoryViewModel
import dev.workout.ui.routines.RoutinesDestination
import dev.workout.ui.routines.RoutinesViewModel
import dev.workout.ui.session.SessionDestination
import dev.workout.ui.finish.FinishDestination
import dev.workout.ui.finish.FinishViewModel
import dev.workout.ui.session.SessionViewModel

@Composable
private fun appContainer(): AppContainer = (LocalContext.current.applicationContext as App).container

@Composable
fun AppNavHost() {
    val navController = rememberNavController()
    val container = appContainer()
    NavHost(
        navController = navController,
        startDestination = RoutinesRoute,
        enterTransition = NavTransitions.enter,
        exitTransition = NavTransitions.exit,
        popEnterTransition = NavTransitions.popEnter,
        popExitTransition = NavTransitions.popExit,
        predictivePopEnterTransition = NavTransitions.predictivePopEnter,
        predictivePopExitTransition = NavTransitions.predictivePopExit,
    ) {
        composable<RoutinesRoute> {
            RoutinesDestination(
                viewModel = viewModel(factory = RoutinesViewModel.factory(container)),
                onOpenSession = { id ->
                    navController.navigate(SessionRoute(id)) { launchSingleTop = true }
                },
                onOpenHistory = { navController.navigate(HistoryRoute) { launchSingleTop = true } },
                onEditRoutine = { id ->
                    navController.navigate(RoutineEditorRoute(id)) { launchSingleTop = true }
                },
            )
        }
        composable<RoutineEditorRoute> { entry ->
            val route = entry.toRoute<RoutineEditorRoute>()
            RoutineEditorDestination(
                viewModel = viewModel(factory = RoutineEditorViewModel.factory(container, route.routineId)),
                onClose = { navController.popBackStack() },
            )
        }
        composable<SessionRoute> { entry ->
            val route = entry.toRoute<SessionRoute>()
            SessionDestination(
                viewModel = viewModel(factory = SessionViewModel.factory(container, route.sessionId)),
                onOpenFinish = {
                    navController.navigate(FinishRoute(route.sessionId)) { launchSingleTop = true }
                },
                onExitToRoutines = { navController.popBackStack(RoutinesRoute, inclusive = false) },
            )
        }
        composable<FinishRoute> { entry ->
            val route = entry.toRoute<FinishRoute>()
            FinishDestination(
                viewModel = viewModel(factory = FinishViewModel.factory(container, route.sessionId)),
                onBack = { navController.popBackStack() },
                // Saving removes both Finish and Session from the back stack.
                onSaved = { navController.popBackStack(RoutinesRoute, inclusive = false) },
                onExitToRoutines = { navController.popBackStack(RoutinesRoute, inclusive = false) },
            )
        }
        composable<HistoryRoute> {
            HistoryDestination(
                viewModel = viewModel(factory = HistoryViewModel.factory(container)),
                onBack = { navController.popBackStack() },
                onOpenSession = { id ->
                    navController.navigate(HistoryDetailRoute(id)) { launchSingleTop = true }
                },
            )
        }
        composable<HistoryDetailRoute> { entry ->
            val route = entry.toRoute<HistoryDetailRoute>()
            HistoryDetailDestination(
                viewModel = viewModel(factory = HistoryDetailViewModel.factory(container, route.sessionId)),
                onBack = { navController.popBackStack() },
            )
        }
    }
}
