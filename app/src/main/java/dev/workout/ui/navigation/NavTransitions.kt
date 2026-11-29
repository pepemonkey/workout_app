package dev.workout.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.navigation.NavBackStackEntry

/**
 * Screen transitions: a new screen slides in from the end edge and the old one drifts a little toward
 * the start. Going back (button or predictive back gesture) reverses it, so the closing screen slides
 * off to the end edge instead of the library's default shrink-to-70% "card" effect.
 */
internal object NavTransitions {
    private const val DURATION_MS = 300

    /** How far the screen underneath moves, as a fraction of the width. */
    private const val PARALLAX = 0.25f

    private fun <T> spec() = tween<T>(DURATION_MS, easing = FastOutSlowInEasing)

    val enter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        slideIntoContainer(SlideDirection.Start, spec())
    }

    val exit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        slideOutOfContainer(SlideDirection.Start, spec()) { (it * PARALLAX).toInt() } + fadeOut(spec(), 0.6f)
    }

    val popEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        slideIntoContainer(SlideDirection.End, spec()) { (it * PARALLAX).toInt() } + fadeIn(spec(), 0.6f)
    }

    val popExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        slideOutOfContainer(SlideDirection.End, spec())
    }

    /** The predictive back gesture uses the same motion, driven by the swipe. */
    val predictivePopEnter: AnimatedContentTransitionScope<NavBackStackEntry>.(Int) -> EnterTransition = {
        popEnter()
    }

    val predictivePopExit: AnimatedContentTransitionScope<NavBackStackEntry>.(Int) -> ExitTransition = {
        popExit()
    }
}
