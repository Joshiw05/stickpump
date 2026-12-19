package de.gymtracker.core.seed

/**
 * Deutsche Übungsnamen für Seed-Übungen. Der deutsche Name wird angezeigt, der englische
 * Originalname bleibt gespeichert, damit die Suche in beiden Sprachen trifft.
 */
object SeedNames {
    /** Ergebnis für eine Seed-Übung: angezeigter Name und englischer Originalname. */
    data class Names(val name: String, val nameEn: String)

    /** Name für eine neu eingefügte Seed-Übung. */
    fun forInsert(english: String, german: String?): Names =
        Names(german?.trim()?.takeIf { it.isNotEmpty() } ?: english, english)

    /**
     * Name für eine schon vorhandene Seed-Übung (Update auf Version mit Übersetzungen).
     * - Schon versorgt (nameEn gesetzt): nichts ändern (null), außer der Name ist eine frühere,
     *   inzwischen verbesserte Übersetzung ([previousGerman]).
     * - Name noch das englische Original: auf Deutsch umstellen.
     * - Vom Nutzer umbenannt: Namen behalten, nur den englischen Namen für die Suche ergänzen.
     */
    fun forExisting(
        currentName: String,
        currentNameEn: String,
        english: String,
        german: String?,
        previousGerman: Collection<String> = emptyList(),
    ): Names? {
        if (currentNameEn.isNotBlank()) {
            // Übersetzung verbessert: nur umbenennen, wenn der Name noch eine frühere Übersetzung ist.
            val g = german?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            return if (currentName != g && currentName in previousGerman) Names(g, currentNameEn) else null
        }
        return if (currentName.trim().equals(english.trim(), ignoreCase = true)) forInsert(english, german)
        else Names(currentName, english)
    }

    /** Anzeigename einer Geräteübung, z. B. "Hoist · Trizepsstrecken (RS-1103)". */
    fun machineName(brand: String, name: String, model: String?): String = buildString {
        append(brand).append(" · ").append(name)
        if (model != null) append(" (").append(model).append(')')
    }
}
