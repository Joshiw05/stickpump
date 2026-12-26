package de.gymtracker.core.nutrition.photo

import kotlin.math.PI

/** Auftrag an das Modell. Der Wortlaut ist gemessen (docs/FOTO-TEST.md), Änderungen daran bitte nur mit neuer Messung. */
object PhotoPrompt {
    private const val BASE = "Welche Lebensmittel sind auf diesem Foto einer Mahlzeit? Schreibe für jedes Lebensmittel, das du siehst, eine Zeile im Format: " +
        "Name | Gramm. Nimm konkrete deutsche Namen wie in einer Nährwerttabelle, mit Zubereitung wenn erkennbar (zum Beispiel \"Hähnchenbrust, gebraten\" " +
        "statt \"Fleisch\"). Führe auch Soßen, Käse und Beläge einzeln auf. Schätze die essbare Menge, die auf dem Foto liegt. " +
        "Jedes Lebensmittel nur einmal, höchstens 10 Zeilen. Antworte nur mit den Zeilen."

    /** [hint] ist der freiwillige Hinweis des Nutzers, zum Beispiel "Pizza, 30 cm". */
    fun build(hint: String): String {
        val clean = hint.replace('"', ' ').replace(Regex("\\s+"), " ").trim()
        return if (clean.isEmpty()) BASE else "$BASE Der Nutzer gibt dazu an: \"$clean\". Nutze das für Namen und Mengen.${pizza(clean)}"
    }

    private val size = Regex("(\\d{2})\\s*(?:cm|zentimeter)", RegexOption.IGNORE_CASE)

    /** Das Modell kann den Durchmesser nicht in Gramm umrechnen (20 cm: 350 g, 30 cm: 450 g). Faustwert: 0,6 g je cm², also rund 420 g bei 30 cm. */
    private fun pizza(hint: String): String {
        val cm = size.find(hint)?.groupValues?.get(1)?.toInt()?.takeIf { it in 15..60 && hint.contains("pizza", ignoreCase = true) } ?: return ""
        val grams = (PI * cm * cm / 4 * 0.6 / 10).toInt() * 10
        return " Eine ganze Pizza mit $cm cm wiegt samt Belag etwa $grams Gramm. Schreibe sie in eine einzige Zeile, ohne den Belag extra aufzuführen."
    }
}
