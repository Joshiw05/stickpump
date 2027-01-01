package de.gymtracker.core.catalog

import de.gymtracker.core.i18n.AppLocale
import de.gymtracker.core.model.Equipment

/** Grundübung (z. B. "Bizepscurl liegend am Kabelzug") und die Variante einer konkreten Übung (z. B. "SZ-Stange"). */
data class ExerciseVariant(
    val baseKey: String,
    val baseName: String,
    val variantLabel: String,
    /** Herstellergerät ("Gym80 · Butterfly (3022)"), null bei herstellerneutralen Übungen. */
    val brand: String? = null,
    /** Bewegung an der Maschine (vereinheitlichtes Muster, z. B. "fly_straight"); gleiche Bewegung = gleiche Übung. */
    val motion: String? = null,
)

/**
 * Fasst Übungen zu Grundübungen zusammen. Stange, Hantelart, Griff und Attachment werden zur Variante,
 * Bewegung, Position (liegend, sitzend, Schrägbank) und Station (Kabelzug, Maschine, Multipresse) bleiben in der Grundübung.
 * Arbeitet auf den deutschen Anzeigenamen; reine Heuristik ohne Datenbankänderung.
 */
object ExerciseGrouping {
    /**
     * Anzeigetext eines Variantennamens. Gespeichert und verglichen wird weiter der deutsche Wert (wie bei den Cardio-Namen),
     * nur die bekannten Teile zwischen den " · " werden übersetzt; alles andere (Marken, Freitext) bleibt unverändert.
     */
    fun displayLabel(label: String): String = if (!AppLocale.isEnglish) label else label.split(" · ").joinToString(" · ") { part ->
        when (part.lowercase()) {
            "standard" -> "Default"
            "langhantel" -> "Barbell"
            "kurzhantel" -> "Dumbbell"
            "sz-stange" -> "EZ bar"
            "kettlebell" -> "Kettlebell"
            "gerade stange" -> "Straight bar"
            "seil" -> "Rope"
            "v-griff" -> "V-handle"
            "einzelgriff" -> "Single handle"
            "band" -> "Band"
            "hantelscheibe" -> "Weight plate"
            "ketten" -> "Chains"
            "zusatzgewicht" -> "Added weight"
            "einarmig" -> "Single-arm"
            "beidarmig" -> "Both-arm"
            "abwechselnd" -> "Alternating"
            "einbeinig" -> "Single-leg"
            "obergriff" -> "Overhand grip"
            "untergriff" -> "Underhand grip"
            "hammergriff" -> "Hammer grip"
            "neutralgriff" -> "Neutral grip"
            "kammgriff" -> "Overhand grip"
            else -> part
        }
    }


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
        """\bmit (?:zwei )?einzelgriff(?:en)?\b""" to "Einzelgriff",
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
    /** Anzeigename einer Maschinen-Grundübung; die deutschen Namen in den Tabellen bleiben Schlüssel und Standard. */
    private fun machineBaseName(de: String): String = if (AppLocale.isEnglish) englishBaseName(de) else de

    /** Name der Maschinen-Grundübung auf Deutsch und Englisch, unabhängig von der App-Sprache (für die Suche). */
    fun machineSearchNames(pattern: String): List<String> =
        MACHINE_BASES[pattern]?.let { (_, de) -> listOf(de, englishBaseName(de)) }.orEmpty()

    /** Namen einer Maschinen-Grundübung ("machine:row") auf Deutsch und Englisch. */
    internal fun machineNamesOf(baseKey: String): List<String> =
        MACHINE_BASES.values.firstOrNull { "machine:${it.first}" == baseKey }?.let { listOf(it.second, englishBaseName(it.second)) }.orEmpty()

    private fun englishBaseName(de: String): String = when (de) {
        "Ab Swing" -> "Ab swing"
        "Abduktoren-Maschine" -> "Hip abductor machine"
        "Adduktoren-Maschine" -> "Hip adductor machine"
        "Bankdrücken an der Maschine" -> "Machine bench press"
        "Bauchmaschine (Crunch)" -> "Ab crunch machine"
        "Beinbeuger kniend" -> "Kneeling leg curl"
        "Beinbeuger liegend" -> "Lying leg curl"
        "Beinbeuger sitzend" -> "Seated leg curl"
        "Beinbeuger stehend" -> "Standing leg curl"
        "Beinpresse" -> "Leg press"
        "Beinstrecker" -> "Leg extension"
        "Belt Squat" -> "Belt squat"
        "Bizepscurl an der Maschine" -> "Machine biceps curl"
        "Brust-Crossover sitzend" -> "Seated chest crossover"
        "Brustpresse" -> "Chest press"
        "Butterfly" -> "Pec fly"
        "Kabelzug Crossover" -> "Cable crossover"
        "Dips an der Maschine" -> "Machine dips"
        "Flys liegend an der Maschine" -> "Lying machine fly"
        "Glute Kickback an der Maschine" -> "Machine glute kickback"
        "Glute-Ham / Reverse Hyper" -> "Glute-ham / reverse hyper"
        "Glute-Ham-Raise" -> "Glute-ham raise"
        "Hackenschmidt-Kniebeuge" -> "Hack squat"
        "Hip Thrust an der Maschine" -> "Machine hip thrust"
        "Hüftmaschine stehend" -> "Standing hip machine"
        "Klimmzug/Dip mit Unterstützung" -> "Assisted pull-up/dip"
        "Kniebeuge an der Maschine" -> "Machine squat"
        "Latzug" -> "Lat pulldown"
        "Nackenmaschine" -> "Neck machine"
        "Negativ-Brustpresse" -> "Decline chest press"
        "Pullover-Maschine" -> "Pullover machine"
        "Reverse Butterfly" -> "Reverse pec fly"
        "Rudern an der Maschine" -> "Machine row"
        "Rudern von oben (High Row)" -> "High row"
        "Rudern von unten (Low Row)" -> "Low row"
        "Rumpfrotation an der Maschine" -> "Torso rotation machine"
        "Rückenstrecker" -> "Back extension"
        "Schrägbankpresse" -> "Incline chest press"
        "Schulterpresse" -> "Shoulder press"
        "Seitheben an der Maschine" -> "Machine lateral raise"
        "Shrugs an der Maschine" -> "Machine shrugs"
        "T-Bar-Rudern" -> "T-bar row"
        "Trizeps an der Maschine" -> "Machine triceps extension"
        "Wadenheben sitzend" -> "Seated calf raise"
        "Wadenheben stehend" -> "Standing calf raise"
        else -> de
    }

    private val MACHINE_BASES: Map<String, Pair<String, String>> by lazy { BASES_PLAIN + EXTRA_BASES }

    /** Hoist-ROC-IT-Varianten (mit Schaukelschlitten) gruppieren wie ihr Grundmuster. */
    private val ROC_IT = mapOf(
        "hoist_chest_press" to "chest_press", "hoist_chest_press_plate" to "chest_press", "chest_press_dual" to "chest_press", "hammer_chest_press" to "chest_press", "hammer_decline_press" to "decline_press", "hammer_mts_decline_press" to "decline_press", "hammer_incline_press" to "incline_press", "gym_incline_press" to "incline_press", "dip_rear" to "dip", "gym_twister" to "rotary", "gym_reverse_fly" to "rear_delt", "gym_abductor" to "abductor", "gym_adductor" to "adductor",
        "gym_leg_press_seated" to "leg_press", "gym_shoulder_press" to "shoulder_press", "gym_back_ext" to "low_back", "gym_pulldown_dual" to "pulldown",
        "gym_overhead_triceps" to "triceps", "gym_glute_kickback" to "glute_kick", "gym_pulldown_single" to "pulldown", "gym_crunch" to "crunch", "hoist_shoulder_press" to "shoulder_press", "hoist_shoulder_press_plate" to "shoulder_press", "hoist_hack_squat_plate" to "hack", "hoist_dip" to "dip",
        "hoist_pulldown" to "pulldown", "hoist_low_back" to "low_back", "hoist_leg_ext" to "leg_ext",
        "hoist_leg_curl" to "leg_curl_seated", "hoist_leg_press" to "leg_press", "hoist_pec_fly" to "fly_straight",
        "hoist_lateral_raise" to "lateral_raise", "hoist_inner_thigh" to "adductor", "hoist_outer_thigh" to "abductor",
        "hoist_glute_master" to "glute_kick",
    )

    private val BASES_PLAIN: Map<String, Pair<String, String>> = mapOf(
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
        "gym_chest_crossover" to ("chest_lever_seated" to "Brust-Crossover sitzend"),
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

    private val EXTRA_BASES: Map<String, Pair<String, String>> = mapOf(
        // Phase 18a: gerätespezifische Muster aus dem Herstellerabgleich.
        "dy_row" to ("high_row" to "Rudern von oben (High Row)"),
        "incline_press_steep" to ("incline_press" to "Schrägbankpresse"),
        "hammer_incline_press_steep" to ("incline_press" to "Schrägbankpresse"),
        "crunch_dual" to ("crunch" to "Bauchmaschine (Crunch)"),
        "crunch_lying" to ("crunch" to "Bauchmaschine (Crunch)"),
        "ab_swing" to ("ab_swing" to "Ab Swing"),
        "leg_curl_kneeling" to ("leg_curl_kneeling" to "Beinbeuger kniend"),
        "tbar_unsupported" to ("tbar" to "T-Bar-Rudern"),
        "machine_bench_lying" to ("chest_press_lying" to "Bankdrücken an der Maschine"),
        "fly_lying" to ("fly_lying" to "Flys liegend an der Maschine"),
        "hammer_super_fly" to ("fly_lying" to "Flys liegend an der Maschine"),
        "ghr" to ("ghr" to "Glute-Ham-Raise"),
        "hip_thrust_machine" to ("hip_thrust_machine" to "Hip Thrust an der Maschine"),
        "pendulum_squat" to ("squat_machine" to "Kniebeuge an der Maschine"),
        "reverse_v_squat" to ("squat_machine" to "Kniebeuge an der Maschine"),
        "belt_squat" to ("belt_squat" to "Belt Squat"),
        "squat_press_lever" to ("leg_press" to "Beinpresse"),
        "leg_press_lever" to ("leg_press" to "Beinpresse"),
        "leg_press_seated_lever" to ("leg_press" to "Beinpresse"),
        "glute_standing_radial" to ("glute_kick" to "Glute Kickback an der Maschine"),
        "multi_hip_standing" to ("multi_hip" to "Hüftmaschine stehend"),
        "rotary_kneeling" to ("rotary" to "Rumpfrotation an der Maschine"),
        "hoist_triceps_press" to ("triceps" to "Trizeps an der Maschine"),
        "hoist_biceps_curl" to ("biceps" to "Bizepscurl an der Maschine"),
        // Gerätespezifische Animation: das Gerät bleibt als Variante der Grundübung wählbar, nur seine eigene Übung zeigt die Animation.
        "hammer_mts_biceps" to ("biceps" to "Bizepscurl an der Maschine"),
        "hoist_mid_row" to ("row" to "Rudern an der Maschine"),
        "hoist_mid_row_plate" to ("row" to "Rudern an der Maschine"),
        "hoist_prone_leg_curl" to ("leg_curl_lying" to "Beinbeuger liegend"),
        "hoist_rotary_calf" to ("calf_seated" to "Wadenheben sitzend"),
        "hoist_calf_seated_plate" to ("calf_seated" to "Wadenheben sitzend"),
        "hoist_abdominals" to ("crunch" to "Bauchmaschine (Crunch)"),
        "hoist_plate_crunch" to ("crunch" to "Bauchmaschine (Crunch)"),
        "hoist_plate_pulldown" to ("pulldown" to "Latzug"),
        "cable_row" to ("row" to "Rudern an der Maschine"),
    ) + ROC_IT.mapValues { (_, base) -> BASES_PLAIN.getValue(base) }

    /**
     * Herstellervarianten derselben Bewegung: Hoist-ROC-IT und gerätespezifische Muster, die sich nur im
     * Gerät (Schaukelsitz, Hebel) unterscheiden, zählen als dieselbe Übung wie ihr Grundmuster.
     */
    private val SAME_MOTION: Map<String, String> = ROC_IT + mapOf(
        "fly" to "fly_bent",
        "hoist_triceps_press" to "triceps",
        "hoist_biceps_curl" to "biceps",
        "hammer_mts_biceps" to "biceps",
        "hammer_incline_press_steep" to "incline_press_steep",
        "hammer_super_fly" to "fly_lying",
        "hoist_mid_row" to "row",
        "hoist_mid_row_plate" to "row",
        "iso_row" to "row",
        "row_seated" to "row",
        "hoist_prone_leg_curl" to "leg_curl_lying",
        "hoist_rotary_calf" to "calf_seated",
        "hoist_calf_seated_plate" to "calf_seated",
        "hoist_abdominals" to "crunch",
        "hoist_plate_crunch" to "crunch",
        "hoist_plate_pulldown" to "pulldown",
        "cable_row" to "row",
        "pulldown_front" to "pulldown_front",
    )

    /** Kurzname der Bewegung, wenn eine Grundübung mehrere Bewegungen hat (z. B. Butterfly gestreckt/angewinkelt). */
    private val MOTION_LABELS: Map<String, String> = mapOf(
        "fly_straight" to "Arme gestreckt",
        "fly_bent" to "Arme angewinkelt, mit Polstern",
        "crunch" to "sitzend",
        "crunch_lying" to "liegend",
        "crunch_dual" to "mit getrennten Griffen",
        "assist_dip_chin" to "kniend",
        "glute_kick" to "kniend",
        "glute_standing_radial" to "stehend, radial",
        "high_row" to "hohes Rudern",
        "dy_row" to "D.Y.-Rudern",
        "incline_press" to "Schrägbank",
        "incline_press_steep" to "steile Schrägbank",
        "pulldown" to "breit",
        "pulldown_front" to "zur Front",
        "leg_press" to "linear",
        "leg_press_lever" to "mit Drehpunkt",
        "leg_press_seated_lever" to "sitzend, Hebel",
        "squat_press_lever" to "Squat Press",
        "squat_machine" to "Kniebeugenmaschine",
        "pendulum_squat" to "Pendulum",
        "reverse_v_squat" to "Reverse V",
        "tbar" to "mit Brustauflage",
        "tbar_unsupported" to "ohne Brustauflage",
        "chest_press" to "Brustpresse",
        "decline_press" to "Negativ",
        "rotary_kneeling" to "kniend",
    )

    /** Vereinheitlichte Bewegung eines Maschinenmusters (gleiche Bewegung = gleicher Wert). */
    fun motionOf(pattern: String): String = SAME_MOTION[pattern] ?: pattern

    /** Kurzname der Bewegung oder null, wenn keiner hinterlegt ist. */
    fun motionLabel(motion: String): String? = MOTION_LABELS[motion]

    fun of(name: String, equipment: Equipment, machinePattern: String? = null): ExerciseVariant {
        if (equipment == Equipment.MACHINE) {
            MACHINE_BASES[machinePattern]?.let { (k, label) ->
                val brand = BRAND.matchEntire(name.trim())
                val variant = brand?.let { m -> "${m.groupValues[1]} · ${m.groupValues[2].trim()} (${m.groupValues[3]})" } ?: name.trim()
                return ExerciseVariant("machine:$k", machineBaseName(label), variant, brand = brand?.let { variant }, motion = motionOf(machinePattern!!))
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

    internal fun key(base: String): String = base.lowercase()
        .replace("bizepscurl", "curl")
        .replace(Regex("""curls\b"""), "curl")
        .replace(Regex("""[^a-zäöüß0-9]"""), "")
}
