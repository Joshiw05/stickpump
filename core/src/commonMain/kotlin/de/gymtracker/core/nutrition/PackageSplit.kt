package de.gymtracker.core.nutrition

/** Portionsrechner: eine Packung, in gleiche Stücke geteilt. */
object PackageSplit {
    /** Gewicht eines Stücks in Gramm; null, solange die Eingaben keinen sinnvollen Wert ergeben. */
    fun pieceGrams(packageG: Double?, pieces: Int?): Double? {
        if (packageG == null || pieces == null || packageG <= 0 || packageG > MAX_PACKAGE_G || pieces !in 1..MAX_PIECES) return null
        return packageG / pieces
    }

    const val MAX_PACKAGE_G = 5000.0
    const val MAX_PIECES = 500
}
