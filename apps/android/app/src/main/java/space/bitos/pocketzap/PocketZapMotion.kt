package space.bitos.pocketzap

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.navigation.NavBackStackEntry

/**
 * Canonical route motion primitives for PocketZap Android.
 *
 * Matches navigation axes to spatial relationships:
 * - Peer bottom tabs: subtle directional micro-slide (18% width) + fade + 0.985->1 scale.
 * - Hierarchical push (Settings): native parallax horizontal slide (100% / -25% + dim).
 * - Utility modal (Assistant): vertical rise from bottom + subtle background scale-down.
 */
internal object PocketZapMotion {
    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
    val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)

    private const val TAB_ENTER_MS = 240
    private const val TAB_EXIT_MS = 160
    private const val PUSH_ENTER_MS = 320
    private const val PUSH_EXIT_MS = 260
    private const val MODAL_ENTER_MS = 300
    private const val MODAL_EXIT_MS = 220

    private val tabOrder = mapOf(
        "dashboard" to 0,
        "ledger" to 1,
        "budgets" to 2,
        "journal" to 3,
    )

    private fun isPeerTab(route: String?): Boolean = route != null && tabOrder.containsKey(route)

    private fun tabDirection(from: String?, to: String?): Int {
        val fromIndex = tabOrder[from] ?: return 1
        val toIndex = tabOrder[to] ?: return 1
        return if (toIndex >= fromIndex) 1 else -1
    }

    fun enterTransition(scope: AnimatedContentTransitionScope<NavBackStackEntry>): EnterTransition {
        val from = scope.initialState.destination.route
        val to = scope.targetState.destination.route

        return when {
            to == "settings" -> {
                slideInHorizontally(
                    animationSpec = tween(PUSH_ENTER_MS, easing = EmphasizedDecelerate),
                    initialOffsetX = { fullWidth -> fullWidth },
                ) + fadeIn(animationSpec = tween(180, easing = EmphasizedDecelerate))
            }
            to == "assistant" -> {
                slideInVertically(
                    animationSpec = tween(MODAL_ENTER_MS, easing = EmphasizedDecelerate),
                    initialOffsetY = { fullHeight -> (fullHeight * 0.28f).toInt() },
                ) + fadeIn(
                    animationSpec = tween(220, easing = EmphasizedDecelerate),
                ) + scaleIn(
                    animationSpec = tween(MODAL_ENTER_MS, easing = EmphasizedDecelerate),
                    initialScale = 0.97f,
                )
            }
            isPeerTab(from) && isPeerTab(to) -> {
                val dir = tabDirection(from, to)
                slideInHorizontally(
                    animationSpec = tween(TAB_ENTER_MS, easing = EmphasizedDecelerate),
                    initialOffsetX = { fullWidth -> (fullWidth * 0.18f * dir).toInt() },
                ) + fadeIn(
                    animationSpec = tween(TAB_ENTER_MS, easing = EmphasizedDecelerate),
                ) + scaleIn(
                    animationSpec = tween(TAB_ENTER_MS, easing = EmphasizedDecelerate),
                    initialScale = 0.985f,
                )
            }
            else -> {
                fadeIn(animationSpec = tween(TAB_ENTER_MS, easing = EmphasizedDecelerate))
            }
        }
    }

    fun exitTransition(scope: AnimatedContentTransitionScope<NavBackStackEntry>): ExitTransition {
        val from = scope.initialState.destination.route
        val to = scope.targetState.destination.route

        return when {
            to == "settings" -> {
                slideOutHorizontally(
                    animationSpec = tween(PUSH_ENTER_MS, easing = EmphasizedDecelerate),
                    targetOffsetX = { fullWidth -> (-fullWidth * 0.24f).toInt() },
                ) + fadeOut(
                    animationSpec = tween(PUSH_EXIT_MS, easing = EmphasizedDecelerate),
                    targetAlpha = 0.84f,
                )
            }
            to == "assistant" -> {
                scaleOut(
                    animationSpec = tween(MODAL_ENTER_MS, easing = EmphasizedDecelerate),
                    targetScale = 0.97f,
                ) + fadeOut(
                    animationSpec = tween(MODAL_EXIT_MS, easing = EmphasizedDecelerate),
                    targetAlpha = 0.88f,
                )
            }
            isPeerTab(from) && isPeerTab(to) -> {
                val dir = tabDirection(from, to)
                slideOutHorizontally(
                    animationSpec = tween(TAB_EXIT_MS, easing = EmphasizedAccelerate),
                    targetOffsetX = { fullWidth -> (-fullWidth * 0.12f * dir).toInt() },
                ) + fadeOut(
                    animationSpec = tween(TAB_EXIT_MS, easing = EmphasizedAccelerate),
                )
            }
            else -> {
                fadeOut(animationSpec = tween(TAB_EXIT_MS, easing = EmphasizedAccelerate))
            }
        }
    }

    fun popEnterTransition(scope: AnimatedContentTransitionScope<NavBackStackEntry>): EnterTransition {
        val from = scope.initialState.destination.route

        return when (from) {
            "settings" -> {
                slideInHorizontally(
                    animationSpec = tween(PUSH_ENTER_MS, easing = EmphasizedDecelerate),
                    initialOffsetX = { fullWidth -> (-fullWidth * 0.24f).toInt() },
                ) + fadeIn(
                    animationSpec = tween(PUSH_ENTER_MS, easing = EmphasizedDecelerate),
                    initialAlpha = 0.84f,
                )
            }
            "assistant" -> {
                scaleIn(
                    animationSpec = tween(MODAL_ENTER_MS, easing = EmphasizedDecelerate),
                    initialScale = 0.97f,
                ) + fadeIn(
                    animationSpec = tween(MODAL_ENTER_MS, easing = EmphasizedDecelerate),
                    initialAlpha = 0.88f,
                )
            }
            else -> enterTransition(scope)
        }
    }

    fun popExitTransition(scope: AnimatedContentTransitionScope<NavBackStackEntry>): ExitTransition {
        val from = scope.initialState.destination.route

        return when (from) {
            "settings" -> {
                slideOutHorizontally(
                    animationSpec = tween(PUSH_EXIT_MS, easing = EmphasizedDecelerate),
                    targetOffsetX = { fullWidth -> fullWidth },
                ) + fadeOut(animationSpec = tween(180, easing = EmphasizedAccelerate))
            }
            "assistant" -> {
                slideOutVertically(
                    animationSpec = tween(MODAL_EXIT_MS, easing = EmphasizedAccelerate),
                    targetOffsetY = { fullHeight -> (fullHeight * 0.28f).toInt() },
                ) + fadeOut(
                    animationSpec = tween(180, easing = EmphasizedAccelerate),
                )
            }
            else -> exitTransition(scope)
        }
    }

    val bottomBarEnter: EnterTransition =
        slideInVertically(
            animationSpec = tween(TAB_ENTER_MS, easing = EmphasizedDecelerate),
            initialOffsetY = { fullHeight -> fullHeight },
        ) + fadeIn(animationSpec = tween(180, easing = EmphasizedDecelerate))

    val bottomBarExit: ExitTransition =
        slideOutVertically(
            animationSpec = tween(180, easing = EmphasizedAccelerate),
            targetOffsetY = { fullHeight -> fullHeight },
        ) + fadeOut(animationSpec = tween(140, easing = EmphasizedAccelerate))
}
