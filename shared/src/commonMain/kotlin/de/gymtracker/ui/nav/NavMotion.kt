package de.gymtracker.ui.nav

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import de.gymtracker.ui.common.StickMotion

/**
 * Bildschirmübergänge nach Material Motion:
 * - zwischen Reitern bewegt das Dock den Bildschirm selbst (`DockState`). Ohne Dock (Zurück-Taste) federt der neue Bildschirm kurz aus der Richtung seines Reiters herein,
 * - in die Tiefe (Detail, Editor) "Shared axis X" (kurzer Versatz nach links plus Überblendung), zurück spiegelbildlich.
 */
internal object NavMotion {
    private const val OUT = 60
    private val roots = TopLevelDestination.entries.map { it.route }

    /** +1 = neuer Reiter liegt rechts, -1 = links, null = kein Wechsel zwischen Reitern. */
    private fun tabSide(tabs: List<String>, from: String?, to: String?): Int? {
        val a = tabs.indexOf(from)
        val b = tabs.indexOf(to)
        return if (a < 0 || b < 0 || a == b) null else if (b > a) 1 else -1
    }

    private fun tabIn(side: Int): EnterTransition =
        if (StickMotion.reduced) EnterTransition.None else slideInHorizontally(spring(dampingRatio = 0.7f, stiffness = 1400f)) { w -> side * w / 6 } +
            scaleIn(spring(dampingRatio = 0.7f, stiffness = 1400f), initialScale = 0.97f) + fadeIn(StickMotion.ease(OUT))

    private fun tabOut(side: Int): ExitTransition =
        slideOutHorizontally(StickMotion.ease(OUT * 2)) { w -> -side * w / 10 } + fadeOut(StickMotion.ease(OUT))

    private fun axis(forward: Boolean): EnterTransition =
        slideInHorizontally(StickMotion.ease(StickMotion.SCREEN_IN_MS)) { w -> (if (forward) 1 else -1) * w / 10 } +
            fadeIn(StickMotion.ease(StickMotion.SCREEN_IN_MS))

    private fun axisOut(forward: Boolean): ExitTransition =
        slideOutHorizontally(StickMotion.ease(StickMotion.SCREEN_OUT_MS)) { w -> (if (forward) -1 else 1) * w / 10 } +
            fadeOut(StickMotion.ease(StickMotion.SCREEN_OUT_MS))

    /** Dashboard-Kachel <-> Ziel-Screen: die Bewegung kommt vom Kachel-Zoom, die Screens blenden nur über. */
    private val zoomTargets = setOf(TopLevelDestination.CALENDAR.route, "body", "body/composition", "today/steps", "today/history")
    private fun isZoom(a: String?, b: String?) =
        (a == TopLevelDestination.TODAY.route && b in zoomTargets) || (b == TopLevelDestination.TODAY.route && a in zoomTargets)

    private fun zoomIn(): EnterTransition = fadeIn(StickMotion.ease(StickMotion.SCREEN_IN_MS))
    private fun zoomOut(): ExitTransition = fadeOut(StickMotion.ease(StickMotion.SCREEN_OUT_MS))

    /** Schritte innerhalb eines Bildschirms (Einrichtung, Scan, Foto): dieselbe Bewegung wie zwischen Bildschirmen. */
    fun step(forward: Boolean): ContentTransform = axis(forward) togetherWith axisOut(forward)

    private fun enter(tabs: List<String>, from: String?, to: String?, forward: Boolean): EnterTransition =
        if (isZoom(from, to)) zoomIn() else tabSide(tabs, from, to)?.let(::tabIn) ?: axis(forward)
    private fun exit(tabs: List<String>, from: String?, to: String?, forward: Boolean): ExitTransition =
        if (isZoom(from, to)) zoomOut() else tabSide(tabs, from, to)?.let(::tabOut) ?: axisOut(forward)

    fun enter(from: String?, to: String?, tabs: List<String> = roots, dock: Boolean = false) = if (dock) EnterTransition.None else enter(tabs, from, to, forward = true)
    fun exit(from: String?, to: String?, tabs: List<String> = roots, dock: Boolean = false) = if (dock) ExitTransition.None else exit(tabs, from, to, forward = true)
    fun popEnter(from: String?, to: String?, tabs: List<String> = roots, dock: Boolean = false) = if (dock) EnterTransition.None else enter(tabs, from, to, forward = false)
    fun popExit(from: String?, to: String?, tabs: List<String> = roots, dock: Boolean = false) = if (dock) ExitTransition.None else exit(tabs, from, to, forward = false)
}
