package de.gymtracker.core.catalog

import de.gymtracker.core.model.Equipment

/** Grundübung (z. B. "Bizepscurl liegend am Kabelzug") und die Variante einer konkreten Übung (z. B. "SZ-Stange"). */
data class ExerciseVariant(val baseKey: String, val baseName: String, val variantLabel: String)

/**
 * Fasst Übungen zu Grundübungen zusammen. Stange, Hantelart, Griff und Attachment werden zur Variante,
 * Bewegung, Position (liegend, sitzend, Schrägbank) und Station (Kabelzug, Maschine, Multipresse) bleiben in der Grundübung.
 * Arbeitet auf den deutschen Anzeigenamen; reine Heuristik ohne Datenbankänderung.
 */
object ExerciseGrouping {

    /** Attachments, die für eine Grundübung am Kabelzug zusätzlich angelegt werden können. */
    val CABLE_ATTACHMENTS = listOf("Gerade Stange", "SZ-Stange", "Seil", "V-Griff", "Einzelgriff")

    /** Hantelarten für freie Grundübungen, mit dem passenden Equipment. */
    val FREE_IMPLEMENTS = linkedMapOf(
        "Langhantel" to Equipment.BARBELL,
        "SZ-Stange" to Equipment.EZ_BAR,
        "Kurzhantel" to Equipment.DUMBBELL,
        "Kettlebell" to Equipment.KETTLEBELL,
    )

    private val BRAND = Regex("""^(.+?) · (.+?)\s*\(([^()]+)\)$""")

    private val PHRASES: List<Pair<Regex, String>> = listOf(
        """\bmit zwei kurzhanteln\b""" to "Kurzhantel",
        """\bmit zwei kettlebells\b""" to "Kettlebell",
        """\bmit (?:langhantel|langstange)\b""" to "Langhantel",
        """\bmit kurzhanteln?\b""" to "Kurzhantel",
        """\bmit kettlebells?\b""" to "Kettlebell",
        """\bmit sz-stange\b""" to "SZ-Stange",
        """\bmit (?:gerader stange|stange)\b""" to "Gerade Stange",
        """\bmit (?:seilgriff|seil)\b""" to "Seil",
        """\bmit v-griff\b""" to "V-Griff",
        """\bmit einzelgriff\b""" to "Einzelgriff",
        """\b(?:mit|und) (?:band|bändern)\b""" to "Band",
        """\bmit (?:hantelscheibe|scheibe)\b""" to "Hantelscheibe",
        """\bmit ketten\b""" to "Ketten",
        """\bmit zusatzgewicht\b""" to "Zusatzgewicht",
        """\bim (?:obergriff|untergriff|hammergriff|neutralgriff|kammgriff)\b""" to "GRIP",
        """\beinarmig(?:e[nmrs]?)?\b""" to "Einarmig",
        """\bbeidarmig(?:e[nmrs]?)?\b""" to "Beidarmig",
        """\babwechselnd\b""" to "Abwechselnd",
        """\beinbeinig(?:e[nmrs]?)?\b""" to "Einbeinig",
    ).map { (p, l) -> Regex(p, RegexOption.IGNORE_CASE) to l }

    private val COMPOUND = Regex("""\b(langhantel|kurzhantel|kettlebell)([a-zäöüß]{4,})""", RegexOption.IGNORE_CASE)
    private val STANDING = Regex("""\bstehend\b""", RegexOption.IGNORE_CASE)

    /**
     * Maschinen werden nach ihrem Bewegungsmuster gruppiert: "Brustpresse" ist die Übung,
     * Hoist, Hammer Strength oder Gym80 sind nur die Variante (welche Maschine).
     */
    private val MACHINE_BASES: Map<String, Pair<String, String>> = mapOf(
        "chest_press" to ("chest_press" to "Brustpresse"),
        "incline_press" to ("incline_press" to "Schrägbankpresse"),
        "decline_press" to ("decline_press" to "Negativ-Brustpresse"),
        "shoulder_press" to ("shoulder_press" to "Schulterpresse"),
        "dip" to ("dip" to "Dips an der Maschine"),
        "assist_dip_chin" to ("assist" to "Klimmzug/Dip mit Unterstützung"),
        "pullover" to ("pullover" to "Pullover-Maschine"),
        "tbar" to ("tbar" to "T-Bar-Rudern"),
        "shrug" to ("shrug" to "Shrugs an der Maschine"),
        "leg_ext" to ("leg_ext" to "Beinstrecker"),
        "leg_curl_seated" to ("leg_curl_seated" to "Beinbeuger sitzend"),
        "leg_curl_lying" to ("leg_curl_lying" to "Beinbeuger liegend"),
        "leg_curl_standing" to ("leg_curl_standing" to "Beinbeuger stehend"),
        "leg_press" to ("leg_press" to "Beinpresse"),
        "calf_seated" to ("calf_seated" to "Wadenheben sitzend"),
        "calf_standing" to ("calf_standing" to "Wadenheben stehend"),
        "glute_kick" to ("glute_kick" to "Glute Kickback an der Maschine"),
        "glute_ham" to ("glute_ham" to "Glute-Ham / Reverse Hyper"),
        "crunch" to ("crunch" to "Bauchmaschine (Crunch)"),
        "low_back" to ("low_back" to "Rückenstrecker"),
        "neck" to ("neck" to "Nackenmaschine"),
        "abductor" to ("abductor" to "Abduktoren-Maschine"),
        "adductor" to ("adductor" to "Adduktoren-Maschine"),
        "lateral_raise" to ("lateral_raise" to "Seitheben an der Maschine"),
        "fly" to ("fly" to "Butterfly"),
        "fly_straight" to ("fly" to "Butterfly"),
        "chest_lever_seated" to ("chest_lever_seated" to "Brust-Crossover sitzend"),
        "rear_delt" to ("rear_delt" to "Reverse Butterfly"),
        "rotary" to ("rotary" to "Rumpfrotation an der Maschine"),
        "squat_machine" to ("squat_machine" to "Kniebeuge an der Maschine"),
        "hack" to ("hack" to "Hackenschmidt-Kniebeuge"),
        "biceps" to ("biceps" to "Bizepscurl an der Maschine"),
        "triceps" to ("triceps" to "Trizeps an der Maschine"),
        "pulldown" to ("pulldown" to "Latzug"),
        "pulldown_front" to ("pulldown" to "Latzug"),
        "iso_row" to ("row" to "Rudern an der Maschine"),
        "row_seated" to ("row" to "Rudern an der Maschine"),
        "low_row" to ("low_row" to "Rudern von unten (Low Row)"),
        "high_row" to ("high_row" to "Rudern von oben (High Row)"),
    )

    fun of(name: String, equipment: Equipment, machinePattern: String? = null): ExerciseVariant {
        if (equipment == Equipment.MACHINE) {
            MACHINE_BASES[machinePattern]?.let { (k, label) ->
                val brand = BRAND.matchEntire(name.trim())
                val variant = brand?.let { m -> "${m.groupValues[1]} · ${m.groupValues[2].trim()} (${m.groupValues[3]})" } ?: name.trim()
                return ExerciseVariant("machine:$k", label, variant)
            }
        }
        BRAND.matchEntire(name.trim())?.let { m ->
            val (brand, machine, model) = m.destructured
            val base = machine.trim()
            return ExerciseVariant(station(equipment) + ":" + key(base), base, "$brand $model")
        }
        var s = name.trim()
        val labels = mutableListOf<String>()
        // Alias in Klammern am Ende, z. B. "(Stirndrücken)", gehört weder zur Grundübung noch zur Variante.
        s = s.replace(Regex("""\s*\([^()]*\)\s*$"""), "")
        // Alles nach " – " ist eine Ausführungsvariante ("– enger Griff", "– Seilgriff").
        val dash = s.indexOf(" – ")
        if (dash >= 0) {
            labels += s.substring(dash + 3).trim().replaceFirstChar { it.uppercase() }.let { if (it == "Seilgriff") "Seil" else it }
            s = s.substring(0, dash)
        }
        for ((re, label) in PHRASES) {
            val found = re.find(s)
            if (found != null) {
                val l = if (label == "GRIP") found.value.substringAfter(' ').replaceFirstChar { it.uppercase() } else label
                if (l !in labels) labels.add(0, l)
                s = re.replace(s, " ")
            }
        }
        COMPOUND.find(s)?.let { m ->
            val impl = m.groupValues[1].lowercase().replaceFirstChar { it.uppercase() }
            if (impl !in labels) labels.add(0, impl)
            val rest = m.groupValues[2]
            s = s.replaceRange(m.range, if (m.range.first == 0) rest.replaceFirstChar { c -> c.uppercaseChar() } else rest)
        }
        s = STANDING.replace(s, " ")
        s = s.replace(Regex("""\s+"""), " ").trim().trimEnd('-', '–', ',').trim()
        s = s.replace(Regex("""\s+(?:und|mit)$"""), "").trim()
        if (s.isEmpty()) s = name.trim()
        val base = s.replaceFirstChar { it.uppercase() }
        if (labels.none { it in FREE_IMPLEMENTS.keys || it == "Band" || it == "Hantelscheibe" }) {
            implementLabel(equipment)?.let { labels.add(0, it) }
        }
        return ExerciseVariant(station(equipment) + ":" + key(base), base, labels.joinToString(" · ").ifEmpty { "Standard" })
    }

    private fun implementLabel(e: Equipment): String? = when (e) {
        Equipment.BARBELL -> "Langhantel"
        Equipment.EZ_BAR -> "SZ-Stange"
        Equipment.DUMBBELL -> "Kurzhantel"
        Equipment.KETTLEBELL -> "Kettlebell"
        Equipment.BANDS -> "Band"
        else -> null
    }

    /** Station bleibt Teil der Grundübung: Kabelzug, Maschine, Multipresse, Körpergewicht oder frei. */
    private fun station(e: Equipment) = when (e) {
        Equipment.CABLE -> "cable"
        Equipment.MACHINE -> "machine"
        Equipment.SMITH_MACHINE -> "smith"
        Equipment.BODYWEIGHT -> "body"
        else -> "free"
    }

    private fun key(base: String): String = base.lowercase()
        .replace("bizepscurl", "curl")
        .replace(Regex("""curls\b"""), "curl")
        .replace(Regex("""[^a-zäöüß0-9]"""), "")
}
