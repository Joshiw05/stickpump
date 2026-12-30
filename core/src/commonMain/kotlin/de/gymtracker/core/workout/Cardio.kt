package de.gymtracker.core.workout

import de.gymtracker.core.i18n.localDecimal
import de.gymtracker.core.i18n.tr
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Eingaben einer Cardio-Einheit. [exerciseId] = Übung aus der Bibliothek, null = nur die Aktivität. */
data class CardioEntry(
    val activity: String,
    val durationSeconds: Int,
    val distanceMeters: Double? = null,
    /** Steigung des Laufbands in Prozent. */
    val inclinePercent: Double? = null,
    val kcal: Int? = null,
    val exerciseId: Long? = null,
)

/** Einfache Cardio-Auswertung aus Dauer und Distanz. */
object CardioMath {
    val ACTIVITIES = listOf("Laufen", "Laufband", "Gehen", "Radfahren", "Rudern", "Crosstrainer", "Treppensteiger", "Seilspringen", "Schwimmen", "Sonstiges")
    const val MAX_INCLINE = 40.0
    const val MAX_KCAL = 10_000

    /** Anzeigename; gespeichert wird immer der deutsche Wert aus [ACTIVITIES]. */
    fun label(activity: String): String = when (activity) {
        "Laufen" -> tr("Laufen", "Running")
        "Laufband" -> tr("Laufband", "Treadmill")
        "Gehen" -> tr("Gehen", "Walking")
        "Radfahren" -> tr("Radfahren", "Cycling")
        "Rudern" -> tr("Rudern", "Rowing")
        "Crosstrainer" -> tr("Crosstrainer", "Elliptical")
        "Treppensteiger" -> tr("Treppensteiger", "Stair climber")
        "Seilspringen" -> tr("Seilspringen", "Jump rope")
        "Schwimmen" -> tr("Schwimmen", "Swimming")
        "Sonstiges" -> tr("Sonstiges", "Other")
        else -> activity
    }

    /** Aktivität einer Übung aus der Bibliothek; unbekannte (eigene) behalten ihren Namen. */
    fun activityOf(externalId: String?, name: String): String = when (externalId) {
        "Running_Treadmill", "Walking_Treadmill" -> "Laufband"
        "Trail_Running_Walking" -> "Laufen"
        "Bicycling", "Bicycling_Stationary", "Recumbent_Bike", "Fan_Bike" -> "Radfahren"
        "Rowing_Stationary" -> "Rudern"
        "Elliptical_Trainer" -> "Crosstrainer"
        "Stairmaster", "Step_Mill" -> "Treppensteiger"
        "Rope_Jumping" -> "Seilspringen"
        "Swimming_Freestyle" -> "Schwimmen"
        else -> name
    }

    /** Steigung lässt sich nur am Laufband einstellen. */
    fun hasIncline(activity: String) = activity == "Laufband"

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

    /** Zwei Nachkommastellen für die laufende Anzeige, z. B. "5,24". */
    fun kilometers(meters: Double): String {
        val hundredths = (meters / 10).roundToLong()
        return "${hundredths / 100}.${(hundredths % 100).toString().padStart(2, '0')}".localDecimal()
    }

    /** Zeile wie "30 min · 5,2 km · 5:46 min/km · 320 kcal". Pace nur für Laufen und Gehen, sonst km/h. */
    fun summary(activity: String, durationSeconds: Int, distanceMeters: Double?, inclinePercent: Double? = null, kcal: Int? = null): String {
        val parts = mutableListOf("${durationSeconds / 60} min")
        if (distanceMeters != null && distanceMeters > 0) {
            parts += "${oneDecimal(distanceMeters / 1000.0)} km"
            if (activity == "Laufen" || activity == "Gehen") {
                paceSecondsPerKm(durationSeconds, distanceMeters)?.let { parts += formatPace(it) }
            } else {
                speedKmh(durationSeconds, distanceMeters)?.let { parts += "${oneDecimal(it)} km/h" }
            }
        }
        if (inclinePercent != null) parts += oneDecimal(inclinePercent) + tr(" % Steigung", " % incline")
        if (kcal != null) parts += "$kcal kcal"
        return parts.joinToString(" · ")
    }

    /** Parst "5,2" oder "5.2" (km) bzw. Minuten; null bei ungültig oder ≤ 0. */
    fun parsePositive(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }
}
