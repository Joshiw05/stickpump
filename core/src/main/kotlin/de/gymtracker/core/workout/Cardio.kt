package de.gymtracker.core.workout

/** Einfache Cardio-Auswertung aus Dauer und Distanz. */
object CardioMath {
    val ACTIVITIES = listOf("Laufen", "Gehen", "Radfahren", "Rudern", "Crosstrainer", "Schwimmen", "Sonstiges")

    fun speedKmh(durationSeconds: Int, distanceMeters: Double?): Double? {
        if (distanceMeters == null || distanceMeters <= 0.0 || durationSeconds <= 0) return null
        return distanceMeters / 1000.0 / (durationSeconds / 3600.0)
    }

    /** Pace in Sekunden pro Kilometer. */
    fun paceSecondsPerKm(durationSeconds: Int, distanceMeters: Double?): Int? {
        if (distanceMeters == null || distanceMeters <= 0.0 || durationSeconds <= 0) return null
        return Math.round(durationSeconds / (distanceMeters / 1000.0)).toInt()
    }

    fun formatPace(secondsPerKm: Int) = "%d:%02d min/km".format(secondsPerKm / 60, secondsPerKm % 60)

    /** Zeile wie "30 min · 5,2 km · 5:46 min/km". Pace nur für Laufen und Gehen, sonst km/h. */
    fun summary(activity: String, durationSeconds: Int, distanceMeters: Double?): String {
        val parts = mutableListOf("${durationSeconds / 60} min")
        if (distanceMeters != null && distanceMeters > 0) {
            parts += "%.1f km".format(java.util.Locale.GERMANY, distanceMeters / 1000.0)
            if (activity == "Laufen" || activity == "Gehen") {
                paceSecondsPerKm(durationSeconds, distanceMeters)?.let { parts += formatPace(it) }
            } else {
                speedKmh(durationSeconds, distanceMeters)?.let { parts += "%.1f km/h".format(java.util.Locale.GERMANY, it) }
            }
        }
        return parts.joinToString(" · ")
    }

    /** Parst "5,2" oder "5.2" (km) bzw. Minuten; null bei ungültig oder ≤ 0. */
    fun parsePositive(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }
}
