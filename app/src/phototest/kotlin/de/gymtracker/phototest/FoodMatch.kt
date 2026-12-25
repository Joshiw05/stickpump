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
        "stück stücke würfel streifen").split(' ').toSet()
    private val rawHints = setOf("roh", "rohe", "rohes", "geraspelt", "geraspelte", "gerieben", "streifen", "geschnitten", "scheiben", "gewürfelt")
    private val pieceEndings = listOf("stückchen", "stücken", "stücke", "stück", "scheiben", "würfel", "streifen", "streuseln", "bällchen")

    /** Tabelle food_alias.tsv: Namen (mit | getrennt), Datenbank-ID, Stückgewicht, Portion. */
    fun loadAliases(lines: Sequence<String>): Map<String, Target> = HashMap<String, Target>(9000).apply {
        lines.forEach { l ->
            val c = l.split('\t')
            if (c.size == 4) { val t = Target(c[1].toLong(), c[2].toInt(), c[3].toInt()); c[0].split('|').forEach { putIfAbsent(it, t) } }
        }
    }

    /**
     * Vom genauen zum ungefähren Treffer: ganzer Name, Teil vor dem Komma, Name ohne Zubereitung, Teile des Namens,
     * dann das Ende zusammengesetzter Wörter ("Rinderschmorbraten" -> "Braten"). Sonst null, der Nutzer sucht selbst.
     */
    fun find(name: String, aliases: Map<String, Target>): Target? {
        val full = normalize(name)
        if (full.isEmpty()) return null
        aliases[full]?.let { return it }
        val words = full.split(' ')
        val head = normalize(name.split(',', '/')[0])
        val core = words.filter { it !in fillers }
        // Rohkost: "Karotten, geraspelt" meint nicht die gekochte Karotte.
        if (words.any { it in rawHints } && words.none { it.startsWith("gekocht") || it.startsWith("gebraten") }) aliases["$head roh"]?.let { return it }
        // Umgestellt oder getrennt geschrieben: "Brot, Vollkorn" -> "Vollkornbrot", "Linsen-Curry" -> "Linsencurry".
        if (core.size == 2) (aliases[core[1] + core[0]] ?: aliases[core[0] + core[1]])?.let { return it }
        aliases[head]?.let { return it }
        for (n in core.size downTo 1) for (i in 0..core.size - n) aliases[core.subList(i, i + n).joinToString(" ")]?.let { return it }
        for (word in core) {
            pieceEndings.firstOrNull { word.endsWith(it) && word.length > it.length + 2 }?.let { end ->
                val stem = word.removeSuffix(end)
                (aliases[stem] ?: aliases[stem.removeSuffix("n")] ?: aliases[stem.removeSuffix("s")])?.let { return it }
            }
            for (k in 1..word.length - 4) aliases[word.substring(k)]?.let { return it }
        }
        return null
    }
}
