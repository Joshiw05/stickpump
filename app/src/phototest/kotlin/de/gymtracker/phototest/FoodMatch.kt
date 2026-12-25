package de.gymtracker.phototest

/** Reine Logik der Foto-Erkennung: Antwort des Modells lesen und Namen auf Datenbankeinträge abbilden. Ohne Android, testbar. */
object FoodMatch {
    data class Detected(val name: String, val grams: Int)

    /** Ziel eines Alltagsnamens: Datenbank-ID, übliches Stückgewicht (0 = nicht zählbar) und übliche Portion. */
    data class Target(val foodId: Long, val pieceG: Int, val portionG: Int)

    private val number = Regex("(\\d+)(?:[.,]\\d+)?")

    private val commaRow = Regex("^(.*\\p{L}.*?)\\s*[,:–-]\\s*((?:ca\\.?\\s*)?\\d[\\d.,\\s–-]*(?:g|gramm)\\b.*)$", RegexOption.IGNORE_CASE)

    /** Gewürze liefern keine nennenswerten Nährwerte und stören nur in der Liste. */
    private val seasoning = Regex("^(schwarzer |weißer )?(salz|pfeffer|gewürze?|gewürzmischung|kräuter)(?=[ ,]|$)", RegexOption.IGNORE_CASE)

    /**
     * Zeilen "Name | Gramm" oder "Name | Anzahl | Gramm"; die letzte Spalte zählt. Bei Spannen ("100-150 g") gilt die Mitte.
     * Doppelte Namen werden zusammengezählt, weil kleine Modelle Zeilen gern wiederholen: identische Zeilen zählen nur einmal.
     */
    fun parse(answer: String): List<Detected> {
        val rows = answer.lines().mapNotNull { line ->
            // Mit einem Hinweis im Auftrag schreibt das Modell manchmal "Name, 250 Gramm" statt "Name | 250 Gramm".
            val row = if ('|' in line) line else line.replace(commaRow, "$1|$2")
            val p = row.split('|').map { it.trim() }.filter { it.isNotEmpty() }
            if (p.size < 2) return@mapNotNull null
            val name = p[0].replace(Regex("\\s*\\([^)]*\\)"), "").trim(' ', '-', '*', '•', '.', '\t').replace(Regex("^\\d+[.)]\\s*"), "")
            val nums = number.findAll(p.last()).map { it.groupValues[1].toLong() }.take(2).toList()
            if (name.none { it.isLetter() } || nums.isEmpty() || seasoning.containsMatchIn(name)) return@mapNotNull null
            val grams = if (nums.size == 2 && Regex("\\d\\s*(-|–|bis)\\s*\\d").containsMatchIn(p.last())) nums.sum() / 2 else nums[0]
            Detected(name, grams.coerceIn(1, 3000).toInt())
        }
        return rows.distinctBy { normalize(it.name) }
    }

    fun normalize(s: String): String = s.lowercase().replace(Regex("\\([^)]*\\)"), "").replace(Regex("[^a-zäöüß ]"), " ")
        .replace("ß", "ss").split(' ').filter { it.isNotEmpty() }.joinToString(" ")

    private val fillers = ("gekocht gekochte gekochter gekochtes gegart gedünstet gebraten gebratene gebratenes gebratener gebacken gebackene geschmort " +
        "gegrillt gegrillte gegrilltes gegrillter gedämpft roh rohe rohes frisch frische frischer frittiert frittierte geröstet geröstete gerösteter " +
        "paniert panierte paniertes gerieben geriebener geschnitten geschnittene gewürfelt gehackt gehackte püriert natur klein kleine kleiner gross " +
        "grosse grosser ganz ganze halbiert geschält gemischt gemischte gemischter gemischtes mit ohne und in aus vom von der die das scheibe scheiben " +
        "stück stücke würfel streifen blatt blätter weich weiche weicher hart harte mix gemisch mischung cm").split(' ').toSet()
    private val rawHints = setOf("roh", "rohe", "rohes", "geraspelt", "geraspelte", "gerieben", "streifen", "geschnitten", "scheiben", "gewürfelt")
    private val pieceEndings = listOf("stückchen", "stücken", "stücke", "stück", "scheiben", "würfel", "streifen", "streuseln", "bällchen", "blätter", "blatt")

    /** Tabelle food_alias.tsv: Namen (mit | getrennt), Datenbank-ID, Stückgewicht, Portion. */
    fun loadAliases(lines: Sequence<String>): Map<String, Target> = HashMap<String, Target>(9000).apply {
        lines.forEach { l ->
            val c = l.split('\t')
            if (c.size == 4) { val t = Target(c[1].toLong(), c[2].toInt(), c[3].toInt()); c[0].split('|').forEach { putIfAbsent(it, t) } }
        }
    }

    /** [exact] ist falsch, wenn nur ein ähnlicher Eintrag gefunden wurde. Die Oberfläche zeigt ihn dann als Ersatz an. */
    data class Match(val target: Target, val exact: Boolean)

    // Danach folgt nur noch, was dabei ist: "Omelett mit Käse", "Thunfisch in Öl".
    private val prepositions = "mit in im auf aus vom von ohne und oder nach an am zu zum zur al alla à".split(' ').toSet()
    /** Gerichte, die auch vor ihrem Zusatz das Hauptwort bleiben: "Pizza Sucuk", "Penne Arrabiata". */
    private val dishes = ("pizza salat omelett omelette döner burger sandwich suppe eintopf auflauf curry risotto lasagne gratin wrap toast brötchen baguette " +
        "nudeln spaghetti penne pasta tagliatelle fusilli rigatoni gnocchi tortellini ravioli reis kuchen torte eis joghurt").split(' ')
    /** Zutaten ohne eigene Gerichte in der Tabelle und ihr nächster Verwandter. */
    private val similar = mapOf("sucuk" to "salami", "chorizo" to "salami", "cabanossi" to "salami", "knoblauchwurst" to "salami")

    /**
     * Erst der genaue Name, dann das nächste Verwandte: Im Deutschen steht das Hauptwort hinten ("Sucuk Pizza" ist eine Pizza, "Thunfischsalat" ein Salat),
     * außer bei einem Gericht mit nachgestelltem Zusatz ("Pizza Sucuk") und vor "mit", "in" oder einem Komma ("Omelett mit Käse").
     * Der Belag allein ist nie ein Treffer. Findet sich das Hauptwort nicht: null, der Nutzer sucht selbst.
     */
    fun find(name: String, aliases: Map<String, Target>): Match? {
        val full = normalize(name)
        if (full.isEmpty()) return null
        exact(name, full, aliases)?.let { return Match(it, true) }
        val related = similar.entries.fold(full) { acc, (a, b) -> acc.replace(a, b) }
        if (related != full) exact(related, related, aliases)?.let { return Match(it, false) }

        val parts = name.replace(Regex("\\([^)]*\\)"), "").split(',', '/').filter { p -> p.any { it.isLetter() } }
        // Nach dem Komma steht nur eine Beschreibung ("Butter, zum Braten") oder die genauere Sorte ("Brot, Fladenbrot").
        val base = normalize(parts.firstOrNull() ?: return null)
        parts.drop(1).map { normalize(it) }.firstOrNull { it.length > base.length && it.endsWith(base) && it in aliases }?.let { return Match(aliases.getValue(it), true) }
        if (parts.drop(1).none { it.trim().first().isUpperCase() }) aliases[base]?.let { return Match(it, true) }
        return parts.firstNotNullOfOrNull { byHeadNoun(normalize(it).split(' '), aliases) }?.let { Match(it, false) }
    }

    private fun byHeadNoun(all: List<String>, aliases: Map<String, Target>): Target? {
        val phrase = all.dropWhile { it in prepositions }.takeWhile { it !in prepositions }
        aliases[phrase.joinToString(" ")]?.let { return it }
        val segment = phrase.filter { it !in fillers }.ifEmpty { return null }
        val head = segment.indexOfLast { it.endsWith("pizza") }.takeIf { it >= 0 }
            ?: segment.indexOfLast { w -> dishes.any { w.endsWith(it) } }.takeIf { it >= 0 } ?: segment.lastIndex
        // Teile des Namens, die das Hauptwort enthalten: lange zuerst, bei gleicher Länge die mit dem Hauptwort am Ende.
        for (n in segment.size downTo 1) for (i in minOf(head, segment.size - n) downTo maxOf(0, head - n + 1)) {
            val part = segment.subList(i, i + n)
            (aliases[part.joinToString(" ")] ?: aliases[part.joinToString("")])?.let { return it }
        }
        val word = segment[head]
        pieceEndings.firstOrNull { word.endsWith(it) && word.length > it.length + 2 }?.let { end ->
            val stem = word.removeSuffix(end)
            (aliases[stem] ?: aliases[stem.removeSuffix("n")] ?: aliases[stem.removeSuffix("s")])?.let { return it }
        }
        // "Eierplatte" ist kein Latte macchiato.
        for (k in 1..word.length - 4) if (!word.endsWith("platte")) aliases[word.substring(k)]?.let { return it }
        return null
    }

    /** Derselbe Name, nur anders geschrieben, umgestellt oder mit Angabe der Zubereitung. */
    private fun exact(name: String, full: String, aliases: Map<String, Target>): Target? {
        aliases[full]?.let { return it }
        val words = full.split(' ')
        val core = words.filter { it !in fillers }
        val head = normalize(name.split(',', '/')[0])
        // Rohkost: "Karotten, geraspelt" meint nicht die gekochte Karotte.
        if (words.any { it in rawHints } && words.none { it.startsWith("gekocht") || it.startsWith("gebraten") }) aliases["$head roh"]?.let { return it }
        aliases[core.joinToString(" ")]?.let { return it }
        // Getrennt geschrieben oder umgestellt: "Linsen-Curry" -> "Linsencurry", "Brot, Vollkorn" -> "Vollkornbrot".
        if (core.size == 2) (aliases[core[0] + core[1]] ?: aliases[core[1] + core[0]] ?: aliases[core[1] + " " + core[0]])?.let { return it }
        return if (words.drop(head.split(' ').size).all { it in fillers }) aliases[head] else null
    }
}
