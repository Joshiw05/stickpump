package de.gymtracker.core.workout

import de.gymtracker.core.i18n.localDecimal
import de.gymtracker.core.i18n.tr
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Einfache Cardio-Auswertung aus Dauer und Distanz. */
object CardioMath {
    val ACTIVITIES = listOf("Laufen", "Gehen", "Radfahren", "Rudern", "Crosstrainer", "Schwimmen", "Sonstiges")

    /** Anzeigename; gespeichert wird immer der deutsche Wert aus [ACTIVITIES]. */
    fun label(activity: String): String = when (activity) {
        "Laufen" -> tr("Laufen", "Running")
        "Gehen" -> tr("Gehen", "Walking")
        "Radfahren" -> tr("Radfahren", "Cycling")
        "Rudern" -> tr("Rudern", "Rowing")
        "Crosstrainer" -> tr("Crosstrainer", "Elliptical")
        "Schwimmen" -> tr("Schwimmen", "Swimming")
        "Sonstiges" -> tr("Sonstiges", "Other")
        else -> activity
    }

    fun speedKmh(durationSeconds: Int, distanceMeters: Double?): Double? {
        if (distanceMeters == null || distanceMeters <= 0.0 || durationSeconds <= 0) return null
        return distanceMeters / 1000.0 / (durationSeconds / 3600.0)
    }

    /** Pace in Sekunden pro Kilometer. */
    fun paceSecondsPerKm(durationSeconds: Int, distanceMeters: Double?): Int? {
        if (distanceMeters == null || distanceMeters <= 0.0 || durationSeconds <= 0) return null
        return (durationSeconds / (distanceMeters / 1000.0)).roundToInt()
    }

    fun formatPace(secondsPerKm: Int) = "${secondsPerKm / 60}:${(secondsPerKm % 60).toString().padStart(2, '0')} min/km"

    /** Eine Nachkommastelle mit Komma, z. B. "5,2". */
    private fun oneDecimal(v: Double): String = (v * 10).roundToLong().let { "${it / 10}.${it % 10}".localDecimal() }

    /** Zeile wie "30 min · 5,2 km · 5:46 min/km". Pace nur für Laufen und Gehen, sonst km/h. */
    fun summary(activity: String, durationSeconds: Int, distanceMeters: Double?): String {
        val parts = mutableListOf("${durationSeconds / 60} min")
        if (distanceMeters != null && distanceMeters > 0) {
            parts += "${oneDecimal(distanceMeters / 1000.0)} km"
            if (activity == "Laufen" || activity == "Gehen") {
                paceSecondsPerKm(durationSeconds, distanceMeters)?.let { parts += formatPace(it) }
            } else {
                speedKmh(durationSeconds, distanceMeters)?.let { parts += "${oneDecimal(it)} km/h" }
            }
        }
        return parts.joinToString(" · ")
    }

    /** Parst "5,2" oder "5.2" (km) bzw. Minuten; null bei ungültig oder ≤ 0. */
    fun parsePositive(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }
}
