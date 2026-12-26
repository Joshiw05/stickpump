package de.gymtracker.core.health

/**
 * Erkennt, dass das System eine Berechtigungsanfrage gar nicht erst gezeigt hat (Android zeigt sie nach zwei Ablehnungen
 * nicht mehr): Es fehlt noch etwas, und das Ergebnis kam sofort zurück. Dann hilft nur der Weg in die Einstellungen.
 */
object PermissionRequest {
    /** Ein echter Dialog braucht länger, als ein Mensch zum Lesen und Tippen braucht. */
    const val INSTANT_MS = 600L

    fun wasBlocked(requested: Set<String>, granted: Set<String>, elapsedMs: Long): Boolean =
        requested.isNotEmpty() && !granted.containsAll(requested) && elapsedMs < INSTANT_MS
}
