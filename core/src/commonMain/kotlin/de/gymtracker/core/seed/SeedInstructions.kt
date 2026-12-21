package de.gymtracker.core.seed

/**
 * Deutsche Ausführungshinweise für Seed-Übungen (eigene Übersetzung der free-exercise-db-Texte).
 * Schritte werden wie im Seed zeilenweise in einem String gespeichert.
 */
object SeedInstructions {
    /** Text für eine neu eingefügte Übung: deutsch, falls vorhanden, sonst das englische Original. */
    fun forInsert(english: String, german: List<String>?): String = join(german) ?: english

    /**
     * Text für eine schon vorhandene Übung. Nur wenn noch das englische Original gespeichert ist
     * (bzw. leer), wird auf Deutsch umgestellt. Vom Nutzer geänderte Texte bleiben unberührt (null).
     */
    fun forExisting(current: String, english: String, german: List<String>?): String? {
        val g = join(german) ?: return null
        if (current == g) return null
        return if (current.isBlank() || current.trim() == english.trim()) g else null
    }

    private fun join(steps: List<String>?): String? =
        steps?.map { it.trim() }?.filter { it.isNotEmpty() }?.takeIf { it.isNotEmpty() }?.joinToString("\n")
}
