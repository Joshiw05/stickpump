package de.gymtracker.phototest

/** Reine Logik der Foto-Erkennung: Antwort des Modells lesen und Datenbank-Treffer auswählen. Ohne Android, testbar. */
object FoodMatch {
    class Detected(val name: String, val count: Int, val grams: Int)

    /** Zeilen "Name | Anzahl | Gramm". Zeilen ohne Gramm-Zahl bekommen 100 g, ungültige Zeilen entfallen. */
    fun parse(answer: String): List<Detected> = answer.lines().mapNotNull { line ->
        val p = line.split('|').map { it.trim() }
        if (p.size < 2) return@mapNotNull null
        val name = p[0].replace(Regex("\\s*\\([^)]*\\)"), "").trim().trim('-', '*', ' ')
        if (name.isEmpty()) return@mapNotNull null
        val count = p[1].filter { it.isDigit() }.toIntOrNull() ?: 0
        val grams = p.getOrNull(2)?.filter { it.isDigit() }?.toIntOrNull() ?: 100
        Detected(name, count.coerceIn(0, 50), grams.coerceIn(5, 2000))
    }

    private val descriptors = setOf("gekocht", "gegart", "gedünstet", "gebraten", "gebacken", "geschmort", "gegrillt", "zubereitet", "gedämpft", "roh", "frisch", "gerieben")
    private fun words(s: String) = s.lowercase().split(Regex("[^\\p{L}]+")).filter { it.isNotEmpty() }
    private fun same(a: String, b: String) = a.take(5) == b.take(5)

    /**
     * Wählt aus [hits] den Eintrag, dessen Wörter alle im gesuchten Namen vorkommen (oder nur die Zubereitung beschreiben).
     * Zusammengesetzte Gerichte ("Nudel - Frikadellen - Pfanne") und Sorten eines Oberbegriffs ("Soße Hollandaise" für "Soße")
     * gewinnen nie still: Dann gibt es keinen Treffer und der Nutzer sucht selbst. Zubereitete Einträge gehen vor rohen.
     */
    fun pick(query: String, hits: List<Pair<String, String>>): Int? {
        val q = words(query)
        var best: Int? = null; var bestScore = Int.MAX_VALUE
        hits.forEachIndexed { i, (name, brand) ->
            if (brand.isNotBlank()) return@forEachIndexed
            val w = words(name)
            if (w.none { hw -> q.any { same(hw, it) } }) return@forEachIndexed
            val extra = w.filter { hw -> hw !in descriptors && q.none { same(hw, it) } }
            if (extra.isNotEmpty()) return@forEachIndexed
            val cooked = w.any { it in descriptors && it != "roh" && it != "frisch" }
            val raw = w.any { it == "roh" || it == "frisch" }
            val score = (if (cooked) 0 else 1) + (if (raw) 2 else 0)
            if (score < bestScore) { bestScore = score; best = i }
        }
        return best
    }
}
