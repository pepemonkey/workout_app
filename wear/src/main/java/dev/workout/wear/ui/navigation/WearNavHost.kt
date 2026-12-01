package dev.workout.wear.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import dev.workout.wear.WearContainer
import dev.workout.wear.ui.finish.FinishScreen
import dev.workout.wear.ui.finish.FinishViewModel
import dev.workout.wear.ui.home.HomeScreen
import dev.workout.wear.ui.home.HomeViewModel
import dev.workout.wear.ui.session.SessionScreen
import dev.workout.wear.ui.session.SessionViewModel
import dev.workout.wear.ui.seteditor.SetEditorScreen
import dev.workout.wear.ui.seteditor.SetEditorViewModel

private const val ROUTE_HOME = "home"
private const val ROUTE_SESSION = "session"
private const val ROUTE_SET = "set/{setId}"
private const val ROUTE_FINISH = "finish"

/**
 * Home → Session → set editor, plus Finish. The phone's published state drives it: a session
 * appearing opens it, a session disappearing (saved or discarded, on either device) returns Home.
 */
@Composable
fun WearNavHost(container: WearContainer) {
    val navController = rememberSwipeDismissableNavController()
    val state by container.phoneLink.state.collectAsStateWithLifecycle()
    val sessionId = state?.session?.id

    LaunchedEffect(sessionId) {
        if (sessionId != null) {
            if (navController.currentDestination?.route == ROUTE_HOME) {
                navController.navigate(ROUTE_SESSION)
            }
        } else if (navController.currentDestination?.route != ROUTE_HOME) {
            navController.popBackStack(ROUTE_HOME, inclusive = false)
        }
    }

    SwipeDismissableNavHost(navController = navController, startDestination = ROUTE_HOME) {
        composable(ROUTE_HOME) {
            HomeScreen(
                viewModel = viewModel(factory = HomeViewModel.factory(container)),
                onResume = { navController.navigate(ROUTE_SESSION) },
            )
        }
        composable(ROUTE_SESSION) {
            SessionScreen(
                viewModel = viewModel(factory = SessionViewModel.factory(container)),
                onEditSet = { setId -> navController.navigate("set/$setId") },
                onFinish = { navController.navigate(ROUTE_FINISH) },
            )
        }
        composable(ROUTE_SET) { entry ->
            val setId = entry.arguments?.getString("setId").orEmpty()
            SetEditorScreen(
                viewModel = viewModel(factory = SetEditorViewModel.factory(container, setId)),
                onClose = { navController.popBackStack() },
            )
        }
        composable(ROUTE_FINISH) {
            FinishScreen(viewModel = viewModel(factory = FinishViewModel.factory(container)))
        }
    }
}
