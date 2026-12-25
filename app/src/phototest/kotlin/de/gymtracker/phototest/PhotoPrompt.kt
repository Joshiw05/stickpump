package de.gymtracker.phototest

/** Auftrag an das Modell. Der Wortlaut ist gemessen (docs/FOTO-TEST.md), Änderungen daran bitte nur mit neuer Messung. */
object PhotoPrompt {
    private const val BASE = "Welche Lebensmittel sind auf diesem Foto einer Mahlzeit? Schreibe für jedes Lebensmittel, das du siehst, eine Zeile im Format: " +
        "Name | Gramm. Nimm konkrete deutsche Namen wie in einer Nährwerttabelle, mit Zubereitung wenn erkennbar (zum Beispiel \"Hähnchenbrust, gebraten\" " +
        "statt \"Fleisch\"). Führe auch Soßen, Käse und Beläge einzeln auf. Schätze die essbare Menge, die auf dem Foto liegt. " +
        "Jedes Lebensmittel nur einmal, höchstens 10 Zeilen. Antworte nur mit den Zeilen."

    /** [hint] ist der freiwillige Hinweis des Nutzers, zum Beispiel "Pizza, 30 cm". */
    fun build(hint: String): String {
        val clean = hint.replace('"', ' ').replace(Regex("\\s+"), " ").trim()
        return if (clean.isEmpty()) BASE else "$BASE Der Nutzer gibt dazu an: \"$clean\". Nutze das für Namen und Mengen."
    }
}
