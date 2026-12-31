package de.gymtracker.core.catalog

/**
 * Übungssuche: jedes Wort der Eingabe muss in einem der Namen vorkommen, egal in welcher Reihenfolge.
 * "reverse butt" findet so auch das Gerät "Butterfly Reverse".
 */
object ExerciseSearch {
    private val WORD_BREAK = Regex("""[\s\-–·()/]+""")

    /** Suchwörter; die englische Mehrzahl wird toleriert ("curls" findet "Curl"). */
    fun words(query: String): List<String> = query.lowercase().split(WORD_BREAK).filter { it.isNotEmpty() }
        .map { if (it.length > 3 && it.endsWith("s") && !it.endsWith("ss")) it.dropLast(1) else it }

    /** Alle Namen einer Übung als ein Vergleichstext. */
    fun haystack(names: List<String>): String = names.joinToString("|") { it.lowercase().replace(WORD_BREAK, "") }

    fun matches(words: List<String>, haystack: String): Boolean = words.all { it in haystack }
}
