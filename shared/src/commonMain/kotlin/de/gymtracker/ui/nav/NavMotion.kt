package de.gymtracker.ui.nav

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally

/**
 * Bildschirmübergänge nach Material Motion:
 * - zwischen Reitern der unteren Leiste "Fade through" (ausblenden, dann leicht vergrößert einblenden),
 * - in die Tiefe (Detail, Editor) "Shared axis X" (kurzer Versatz nach links plus Überblendung), zurück spiegelbildlich.
 */
internal object NavMotion {
    private const val DURATION = 280
    private const val OUT = 90
    private val roots = TopLevelDestination.entries.map { it.route }.toSet()

    private fun isLateral(from: String?, to: String?) = from in roots && to in roots

    private fun fadeThroughIn(): EnterTransition =
        fadeIn(tween(DURATION - OUT, delayMillis = OUT, easing = LinearOutSlowInEasing)) +
            scaleIn(tween(DURATION - OUT, delayMillis = OUT, easing = LinearOutSlowInEasing), initialScale = 0.96f)

    private fun fadeThroughOut(): ExitTransition = fadeOut(tween(OUT, easing = FastOutSlowInEasing))

    private fun axis(forward: Boolean): EnterTransition =
        slideInHorizontally(tween(DURATION, easing = FastOutSlowInEasing)) { w -> (if (forward) 1 else -1) * w / 10 } +
            fadeIn(tween(DURATION, easing = LinearOutSlowInEasing))

    private fun axisOut(forward: Boolean): ExitTransition =
        slideOutHorizontally(tween(DURATION, easing = FastOutSlowInEasing)) { w -> (if (forward) -1 else 1) * w / 10 } +
            fadeOut(tween(DURATION / 2, easing = FastOutSlowInEasing))

    /** Dashboard-Kachel <-> Ziel-Screen: die Bewegung kommt vom Kachel-Zoom, die Screens blenden nur über. */
    private val zoomTargets = setOf(TopLevelDestination.CALENDAR.route, "body")
    private fun isZoom(a: String?, b: String?) =
        (a == TopLevelDestination.TODAY.route && b in zoomTargets) || (b == TopLevelDestination.TODAY.route && a in zoomTargets)

    private fun zoomIn(): EnterTransition = fadeIn(tween(220, easing = LinearOutSlowInEasing))
    private fun zoomOut(): ExitTransition = fadeOut(tween(300, easing = FastOutSlowInEasing))

    fun enter(from: String?, to: String?): EnterTransition =
        if (isZoom(from, to)) zoomIn() else if (isLateral(from, to)) fadeThroughIn() else axis(forward = true)
    fun exit(from: String?, to: String?): ExitTransition =
        if (isZoom(from, to)) zoomOut() else if (isLateral(from, to)) fadeThroughOut() else axisOut(forward = true)
    fun popEnter(from: String?, to: String?): EnterTransition =
        if (isZoom(from, to)) zoomIn() else if (isLateral(from, to)) fadeThroughIn() else axis(forward = false)
    fun popExit(from: String?, to: String?): ExitTransition =
        if (isZoom(from, to)) zoomOut() else if (isLateral(from, to)) fadeThroughOut() else axisOut(forward = false)
}
