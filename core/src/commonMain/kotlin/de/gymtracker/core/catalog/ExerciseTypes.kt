package de.gymtracker.core.catalog

import de.gymtracker.core.i18n.AppLocale
import de.gymtracker.core.i18n.tr
import de.gymtracker.core.model.Equipment

/**
 * Platz einer Übung in der Bibliothek: der Übungstyp ([typeKey]), darunter die Ausführung ([option], leer = allgemein)
 * oder das Herstellergerät ([brand]) und der Griff.
 */
data class ExercisePlace(
    val typeKey: String,
    /** Name des Übungstyps, null = kein eigener Eintrag in der Tabelle, dann gilt [fallbackName]. */
    val typeName: String?,
    val fallbackName: String,
    val option: String,
    val brand: String?,
    val motion: String?,
    val grip: Grip,
    val axes: GripAxes,
    /** Ausführung ohne Hersteller, zu der ein Gerät gehört (z. B. "D.Y.-Rudern"), leer = allgemein. */
    val generic: String = option,
)

/**
 * Jeder Übungstyp steht genau einmal in der Bibliothek. Diese Tabelle führt die Grundübungen aus [ExerciseGrouping]
 * zusammen. Regeln: Übungen, die man klassisch mit freien Gewichten macht (Bankdrücken), sind ein anderer Typ als
 * typische Geräteübungen (Brustpresse); flach, schräg und negativ sind eigene Typen.
 * Reine Anzeige, an der Datenbank und am Verlauf ändert sie nichts.
 */
object ExerciseTypes {
    private class Type(val key: String, val de: String, val en: String)

    private val types = LinkedHashMap<String, Type>()
    /** Grundübung -> (Typ, Zusatz zur Ausführung). */
    private val members = HashMap<String, Pair<String, String>>()

    /** [members]: "station|Grundübung" oder "station|Grundübung|Zusatz". */
    private fun type(key: String, de: String, en: String, vararg members: String) {
        types[key] = Type(key, de, en)
        for (m in members) {
            val p = m.split('|')
            val base = if (p[0] == "machine") "machine:${p[1]}" else "${p[0]}:${ExerciseGrouping.key(p[1])}"
            this.members[base] = key to p.getOrElse(2) { "" }
        }
        // Eigene Übungen heißen wie der Typ, in beiden Sprachen.
        for (station in members.map { it.substringBefore('|') }.distinct()) for (name in listOf(de, en)) {
            this.members.getOrPut("$station:${ExerciseGrouping.key(name)}") { key to "" }
        }
    }

    init {
        // Brust
        type("bench", "Bankdrücken", "Bench press", "free|Bankdrücken", "smith|Bankdrücken an der Multipresse|Multipresse", "free|Bankdrücken mit Reverse-Band|Reverse-Band",
            "free|Board Press|Board Press", "free|Pin Presses|Pin Press", "free|Guillotine-Bankdrücken|Guillotine", "free|Bankdrücken zum Hals|Guillotine", "free|Bankdrücken zum Hals (Neck Press)|Guillotine", "free|Drücken", "free|Reverse Bankdrücken für Trizeps|Untergriff")
        type("incline_bench", "Schrägbankdrücken", "Incline bench press", "free|Schrägbankdrücken", "smith|Schrägbankdrücken an der Multipresse|Multipresse")
        type("decline_bench", "Negativ-Bankdrücken", "Decline bench press", "free|Negativ-Bankdrücken", "smith|Negativ-Bankdrücken an der Multipresse|Multipresse", "smith|Negativ-Drücken an der Multipresse|Multipresse")
        type("floor_press", "Floor Press (Bodendrücken)", "Floor press", "free|Floor Press", "free|Bodendrücken")
        type("chest_press", "Brustpresse", "Chest press", "machine|chest_press", "machine|chest_press_lying|Liegend", "cable|Brustdrücken am Kabelzug|Kabelzug")
        type("incline_press", "Brustpresse schräg", "Incline chest press", "machine|incline_press", "cable|Schrägbank-Brustdrücken am Kabelzug|Kabelzug")
        type("decline_press", "Brustpresse negativ", "Decline chest press", "machine|decline_press")
        type("butterfly", "Butterfly", "Pec fly", "machine|fly", "machine|fly_lying|Liegend", "machine|chest_lever_seated|Crossover sitzend")
        type("cable_cross", "Kabelzug-Crossover", "Cable crossover", "cable|Kabelzug-Crossover", "machine|cable_cross", "cable|Kabelzug-Crossover von unten|Von unten", "cable|Iron Cross am Kabelzug|Iron Cross")
        type("flyes", "Fliegende", "Dumbbell fly", "free|Fliegende", "free|Fliegende auf der Flachbank", "cable|Fliegende am Kabelzug auf flacher Bank|Kabelzug")
        type("incline_flyes", "Fliegende auf der Schrägbank", "Incline fly", "free|Fliegende auf der Schrägbank", "cable|Fliegende auf der Schrägbank am Kabelzug|Kabelzug")
        type("decline_flyes", "Fliegende negativ", "Decline fly", "free|Fliegende negativ")
        type("pushup", "Liegestütz", "Push-up", "body|Liegestütz", "body|Liegestütze", "body|Liegestütz erhöht|Hände erhöht", "body|Liegestütze mit erhöhten Füßen|Füße erhöht", "body|Negativ-Liegestütz|Füße erhöht",
            "free|Liegestütz am Schlingentrainer|Schlingentrainer", "free|Liegestütze mit Füßen auf dem Gymnastikball|Füße auf dem Gymnastikball", "body|Liegestütz auf Kurzhantel|Auf Kurzhantel")
        type("dips", "Dips", "Dips", "free|Dips", "body|Dips", "free|Dips am Barren|Barren", "free|Ringdips|Ringe")
        type("bench_dips", "Bankdips", "Bench dips", "body|Bankdips", "free|Bankdips")
        type("pullover", "Pullover", "Pullover", "free|Pullover")
        // Rücken
        type("lat_pulldown", "Latzug", "Lat pulldown", "machine|pulldown", "cable|Latziehen", "cable|Latziehen am Kabelzug", "cable|Latziehen zur Brust", "cable|Latziehen zum Nacken|Zum Nacken",
            "cable|Latziehen mit vollem Bewegungsumfang")
        type("straight_arm_pulldown", "Gestrecktes Latziehen", "Straight-arm pulldown", "cable|Gestrecktes Latziehen", "cable|Gestrecktes Latziehen auf der Schrägbank|Schrägbank")
        type("pullup", "Klimmzug", "Pull-up", "body|Klimmzug", "body|Klimmzüge", "free|Klimmzug", "free|Klimmzug im Wechselgriff|Wechselgriff", "free|Klimmzug mit Bandunterstützung|Bandunterstützung",
            "free|Klimmzug von Seite zu Seite|Seite zu Seite", "body|Klimmzug zum Nacken|Zum Nacken", "free|Gironda-Brustbein-Klimmzüge|Zum Brustbein (Gironda)", "machine|assist|Maschine mit Unterstützung")
        type("cable_row", "Rudern am Kabelzug", "Seated cable row", "cable|Rudern sitzend am Kabelzug", "cable|Rudern am Kabelzug erhöht|Erhöht", "cable|Shotgun-Rudern|Shotgun")
        type("high_pulley_row", "Rudern am hohen Kabelzug kniend", "Kneeling high pulley row", "cable|Rudern am hohen Kabelzug im Kniestand")
        type("bent_row", "Vorgebeugtes Rudern", "Bent-over row", "free|Vorgebeugtes Rudern", "free|Rudern", "smith|Vorgebeugtes Rudern an der Multipresse|Multipresse", "free|Rudern mit langer Stange|Lange Stange")
        type("bench_row", "Rudern auf der Schrägbank", "Incline bench row", "free|Rudern auf der Schrägbank")
        type("inverted_row", "Umgekehrtes Rudern", "Inverted row", "free|Umgekehrtes Rudern", "free|Umgekehrtes Rudern mit Schlingen|Schlingentrainer", "free|Rudern am Schlingentrainer|Schlingentrainer", "free|Rudern mit Körpergewicht")
        type("rear_delt_row", "Rudern für hintere Schulter", "Rear delt row", "free|Rudern für hintere Schulter", "cable|Rudern hintere Schulter am Kabelzug|Kabelzug")
        type("tbar", "T-Bar-Rudern", "T-bar row", "machine|tbar", "free|T-Bar-Rudern mit Griff")
        type("shrug", "Schulterheben (Shrugs)", "Shrugs", "free|Schulterheben", "free|Schulterheben hinter dem Rücken|Hinter dem Rücken", "smith|Schulterheben hinter dem Rücken an der Multipresse|Multipresse · Hinter dem Rücken",
            "cable|Schulterheben am Kabelzug|Kabelzug")
        type("back_extension", "Rückenstrecker auf der Bank", "Back extension bench", "free|Rückenstrecker", "free|Rückenstrecker mit Gewichtsball|Gewichtsball", "body|Rückenstrecker ohne Hyperextension-Bank|Ohne Bank")
        type("back_extension_machine", "Rückenstrecker an der Maschine", "Back extension machine", "machine|low_back")
        type("deadlift", "Kreuzheben", "Deadlift", "free|Kreuzheben", "free|Kreuzheben mit Reverse-Band|Reverse-Band", "free|Kreuzheben mit Trap-Bar|Trap-Bar", "free|Defizit-Kreuzheben|Defizit", "cable|Kreuzheben am Kabelzug|Kabelzug", "machine|kreuzhebenanderhebelmaschine|Hebelmaschine")
        type("sumo", "Sumo-Kreuzheben", "Sumo deadlift", "free|Sumo-Kreuzheben", "free|Sumo-Kreuzheben mit Reverse-Band|Reverse-Band")
        type("stiff_deadlift", "Gestrecktes Kreuzheben", "Stiff-legged deadlift", "free|Gestrecktes Kreuzheben", "smith|Gestrecktes Kreuzheben an der Multipresse|Multipresse")
        type("rack_pull", "Rack Pull", "Rack pull", "free|Rack Pull", "free|Rack Pulls")
        type("good_morning", "Good Morning", "Good morning", "free|Good Morning", "free|Good Morning mit gestreckten Beinen|Gestreckte Beine", "free|Good Morning sitzend|Sitzend",
            "free|Good Morning mit hängender Stange|Hängende Stange", "free|Good Morning von den Safety-Pins|Von den Safety-Pins")
        // Schultern
        type("shoulder_press", "Schulterpresse", "Shoulder press machine", "machine|shoulder_press", "cable|Schulterdrücken am Kabelzug|Kabelzug", "cable|Schulterdrücken sitzend am Kabelzug|Kabelzug · Sitzend")
        type("overhead_press", "Schulterdrücken", "Overhead press", "free|Schulterdrücken", "free|Schulterdrücken sitzend|Sitzend", "free|Sitzendes Drücken|Sitzend", "free|Military Press|Military Press",
            "free|Kettlebell-Drücken", "smith|Überkopfdrücken an der Multipresse|Multipresse")
        type("bradford", "Bradford-Drücken", "Bradford press", "free|Bradford-Drücken", "free|Bradford-/Rocky-Drücken")
        type("arnold", "Arnold-Press", "Arnold press", "free|Arnold-Press")
        type("push_press", "Push Press", "Push press", "free|Push Press")
        type("neck_press", "Nackendrücken", "Neck press", "free|Nackendrücken")
        type("lateral_raise", "Seitheben", "Lateral raise", "free|Seitheben", "free|Seitheben mit gebeugten Armen|Gebeugte Arme", "free|Seitheben sitzend|Sitzend", "free|Seitheben liegend|Liegend", "free|Seitheben auf der Schrägbank|Schrägbank")
        type("lateral_raise_cable", "Seitheben am Kabelzug", "Cable lateral raise", "cable|Seitheben am Kabelzug", "cable|Seitheben am unteren Kabelzug", "cable|Seitheben sitzend am Kabelzug|Sitzend")
        type("front_lateral_raise", "Seitheben mit Frontheben", "Front and lateral raise", "free|Seitheben mit Frontheben", "free|Front- und Seitheben im Wechsel|Im Wechsel")
        type("front_raise", "Frontheben", "Front raise", "free|Frontheben", "free|Frontheben mit einer Kurzhantel", "free|Frontheben auf der Schrägbank|Schrägbank", "free|Frontheben über Kopf|Über Kopf", "free|Frontheben mit gestreckten Armen über Kopf|Über Kopf",
            "cable|Frontheben am Kabelzug|Kabelzug")
        type("incline_raise", "Schulterheben auf der Schrägbank", "Incline shoulder raise", "free|Schulterheben auf der Schrägbank")
        type("rear_delt", "Reverse Butterfly", "Reverse pec fly", "machine|rear_delt", "cable|Fliegende hintere Schulter am Kabelzug|Kabelzug")
        type("reverse_flyes", "Reverse Fliegende", "Reverse fly", "free|Reverse Fliegende", "free|Reverse Fliegende mit Außenrotation|Mit Außenrotation", "free|Reverse Fliegende am Schlitten|Schlitten", "free|Fliegende für den Rücken",
            "free|Hintere Schulter Heben sitzend vorgebeugt|Sitzend vorgebeugt", "free|Hintere Schulter heben liegend|Liegend", "free|Seitheben hintere Schulter liegend|Liegend",
            "free|Vorgebeugtes Seitheben hintere Schulter , Kopf auf Bank|Kopf auf der Bank", "cable|Vorgebeugtes Seitheben am unteren Kabelzug|Kabelzug")
        type("linear_jammer", "Linear Jammer", "Linear jammer", "free|Linear Jammer", "free|Landmine Linear Jammer|Mit Griff und Kniebeuge")
        type("upright_row", "Aufrechtes Rudern", "Upright row", "free|Aufrechtes Rudern", "cable|Aufrechtes Rudern am Kabelzug|Kabelzug")
        type("external_rotation", "Außenrotation", "External rotation", "free|Außenrotation", "cable|Außenrotation am Kabelzug|Kabelzug")
        type("internal_rotation", "Innenrotation", "Internal rotation", "free|Innenrotation", "cable|Innenrotation am Kabelzug|Kabelzug")
        // Bizeps
        type("curl", "Bizepscurl", "Biceps curl", "free|Bizepscurl", "free|Bizepscurl in Rückenlage|Rückenlage", "free|Bizepscurl sitzend|Sitzend")
        type("cable_curl", "Bizepscurl am Kabelzug", "Cable curl", "cable|Bizepscurl am Kabelzug", "cable|Curls am hohen Kabelzug|Hoher Zug")
        type("lying_cable_curl", "Bizepscurl liegend am Kabelzug", "Lying cable curl", "cable|Bizepscurl liegend am Kabelzug")
        type("incline_curl", "Schrägbank-Bizepscurl", "Incline curl", "free|Schrägbank-Bizepscurl", "free|Schrägbank-Curl für den inneren Bizeps|Innerer Bizeps")
        // Brust an der Bank, im Gegensatz zum Schrägbank-Bizepscurl mit dem Rücken an der Bank.
        type("spider_curl", "Spider Curl", "Spider curl", "free|Spider Curl", "free|Spider Curl auf hoher Flachbank|Hohe Flachbank", "free|Curl bäuchlings auf der Schrägbank", "free|Curl liegend an der Schrägbank", "free|Bizepscurl über Schrägbank|Stehend")
        type("hammer_curl", "Hammercurl", "Hammer curl", "free|Hammercurl", "free|Hammercurl quer vor dem Körper|Quer vor dem Körper", "cable|Hammercurl am Kabelzug|Kabelzug", "free|Schrägbank-Hammercurls|Schrägbank")
        type("concentration_curl", "Konzentrationscurl", "Concentration curl", "free|Konzentrationscurl", "free|Konzentrationscurl sitzend|Sitzend")
        type("reverse_curl", "Reverse Curl", "Reverse curl", "free|Reverse Curl", "cable|Reverse Curl am Kabelzug|Kabelzug")
        type("preacher_curl", "Scottcurl", "Preacher curl", "free|Scottcurl", "cable|Scottcurl am Kabelzug|Kabelzug")
        type("inner_curl", "Innerer Bizepscurl", "Inner biceps curl", "free|Innerer Bizepscurl", "free|Innerer Bizepscurl sitzend|Sitzend")
        type("wrist_curl_bench", "Handgelenkcurl über der Bank", "Wrist curl over a bench", "free|Handgelenkcurl über der Bank")
        type("wrist_curl_seated", "Unterarmcurl sitzend", "Seated wrist curl", "free|Unterarmcurl sitzend", "cable|Unterarmcurl sitzend am unteren Kabelzug|Kabelzug")
        // Trizeps
        type("pushdown", "Trizepsdrücken am Kabel", "Triceps pushdown", "cable|Trizepsdrücken am Kabel", "cable|Trizepsstrecken am Kabelzug")
        type("overhead_triceps_cable", "Trizepsstrecken über Kopf am Kabelzug", "Cable overhead triceps extension", "cable|Trizepsstrecken über Kopf", "cable|Überkopf-Trizepsstrecken am Kabelzug", "cable|Trizepsstrecken am unteren Kabelzug")
        type("overhead_triceps", "Trizepsstrecken über Kopf", "Overhead triceps extension", "free|Trizepsstrecken über Kopf", "free|Überkopf-Trizepsstrecken", "free|Trizepsstrecken", "free|Trizepsdrücken sitzend|Sitzend",
            "free|Trizepsstrecken über Kopf mit Speed-Band", "free|Trizepsstrecken über Kopf am Schlitten|Schlitten")
        type("skull_crusher", "Stirndrücken (Skull Crusher)", "Skull crusher", "free|Stirndrücken", "free|Stirndrücken (French Press) liegend", "free|Skull Crushers liegend", "free|Liegendes Trizepsstrecken",
            "free|Liegendes Trizepsstrecken hinter dem Kopf|Hinter dem Kopf", "free|Trizepsstrecken negativ|Negativ", "free|Trizepsstrecken auf der Schrägbank|Schrägbank")
        type("kickback", "Trizeps-Kickback", "Triceps kickback", "free|Trizeps-Kickback", "free|Trizepsstrecken vorgebeugt", "free|Trizepsstrecken sitzend vorgebeugt|Sitzend")
        // Beine
        type("squat", "Kniebeuge", "Squat", "free|Kniebeuge", "body|Kniebeuge mit Körpergewicht|Körpergewicht", "free|Kniebeugen mit enger Stellung|Enge Stellung", "smith|Kniebeuge an der Multipresse|Multipresse",
            "free|Tiefe Kniebeuge|Tief", "free|Schnelle Kniebeugen|Schnell", "free|Kniebeuge mit Plate Movers|Plate Movers", "free|Power-Kniebeuge mit Reverse-Band|Reverse-Band")
        type("front_squat", "Frontkniebeuge", "Front squat", "free|Frontkniebeuge", "free|Frontkniebeugen", "free|Frontkniebeuge zur Bank|Zur Bank")
        type("box_squat", "Kastenkniebeuge", "Box squat", "free|Kastenkniebeuge", "free|Kniebeuge zur Bank|Zur Bank", "free|Schnelle Box-Kniebeuge|Schnell", "free|Kniebeuge auf hoher Box|Hohe Box")
        type("goblet_squat", "Goblet-Kniebeuge", "Goblet squat", "free|Goblet-Kniebeuge", "free|Goblet-Kniebeuge zur Bank|Zur Bank")
        type("pistol_squat", "Pistol Squat", "Pistol squat", "free|Pistol Squat", "smith|Kniebeuge (Pistol Squat) an der Multipresse|Multipresse")
        type("split_squat", "Split Squat", "Split squat", "free|Split Squat", "free|Split Squat am Schlingentrainer|Schlingentrainer", "smith|Bulgarische Kniebeuge an der Multipresse|Multipresse · Bulgarisch")
        type("hack_squat_barbell", "Hackenschmidt-Kniebeuge mit Langhantel", "Barbell hack squat", "free|Hackenschmidt-Kniebeuge")
        type("jump_squat", "Sprungkniebeuge", "Jump squat", "free|Sprungkniebeuge", "body|Sprung-Kniebeuge ohne Gewicht|Körpergewicht")
        type("lunge", "Ausfallschritt", "Lunge", "free|Ausfallschritt", "free|Ausfallschritte", "free|Ausfallschritt rückwärts|Rückwärts", "free|Ausfallschritt rückwärts erhöht|Rückwärts erhöht", "free|Ausfallschritte gehend|Gehend",
            "body|Ausfallschritte gehend mit Körpergewicht|Gehend · Körpergewicht")
        type("step_up", "Step-ups", "Step-ups", "free|Step-ups", "body|Step-up mit Kniehub|Mit Kniehub")
        type("calf_press", "Wadenpresse an der Beinpresse", "Calf press on the leg press")
        type("calf_seated", "Wadenheben sitzend", "Seated calf raise", "machine|calf_seated", "free|Wadenheben sitzend")
        type("leg_curl_seated", "Beinbeuger sitzend", "Seated leg curl", "machine|leg_curl_seated", "free|Beinbeuger sitzend")
        type("glute_bridge", "Glute Bridge", "Glute bridge", "body|Glute Bridge", "free|Glute Bridge", "body|Beckenheben", "free|Beckenheben", "free|Glute Bridge auf dem Gymnastikball|Gymnastikball")
        type("glute_ham", "Glute-Ham-Raise", "Glute-ham raise", "machine|ghr", "body|Glute-Ham-Raise am Boden|Am Boden", "body|Natural Glute-Ham-Raise|Ohne Gerät")
        type("reverse_hyper", "Reverse Hyperextension", "Reverse hyperextension", "machine|glute_ham")
        type("hip_adduction", "Hüftadduktion", "Hip adduction", "free|Hüftadduktion", "cable|Hüftadduktion am Kabelzug|Kabelzug")
        // Olympisches Heben
        type("clean", "Umsetzen", "Clean", "free|Umsetzen", "free|Umsetzen , offene Handfläche|Offene Handfläche")
        type("hang_clean", "Umsetzen aus dem Hang", "Hang clean", "free|Umsetzen aus dem Hang", "smith|Umsetzen aus dem Hang an der Multipresse|Multipresse")
        type("clean_jerk", "Umsetzen und Stoßen", "Clean and jerk", "free|Umsetzen und Stoßen")
        type("jerk", "Stoßen", "Jerk", "free|Stoßen")
        type("snatch", "Reißen", "Snatch", "free|Reißen")
        type("get_up", "Turkish Get-up", "Turkish get-up", "free|Turkish Get-up")
        // Bauch
        type("crunch", "Crunch", "Crunch", "body|Crunch", "body|Crunches", "free|Crunch", "body|Negativ-Crunch|Negativ", "body|Crunch diagonal|Diagonal")
        type("cable_crunch", "Crunch am Kabelzug", "Cable crunch", "cable|Crunch am Kabelzug")
        type("oblique_crunch", "Seitliche Crunches", "Oblique crunches", "body|Seitliche Crunches", "body|Negativ-Crunch für die schrägen Bauchmuskeln|Negativ")
        type("reverse_crunch", "Reverse Crunch", "Reverse crunch", "body|Reverse Crunch", "body|Beckenheben mit gebeugten Knien|Beckenheben")
        type("leg_pull_in", "Beine anziehen", "Leg pull-in", "body|Beine anziehen", "body|Beine anziehen auf flacher Bank|Auf der Bank")
        type("situp", "Sit-up", "Sit-up", "body|Sit-up", "free|Sit-up")
        type("rollout", "Ab-Rollout", "Ab rollout", "free|Ab-Rollout", "free|Langhantel-Rollout von der Bank|Von der Bank", "free|Bauchroller|Bauchroller")
        type("russian_twist", "Russian Twist", "Russian twist", "body|Russian Twist", "cable|Russian Twist am Kabelzug|Kabelzug")
        type("windmill", "Windmühle", "Windmill", "free|Windmühle", "free|Kettlebell-Windmühle")
        type("side_bend", "Seitbeugen", "Side bend", "free|Seitbeugen", "free|Seitbeugen mit Gewichtsball|Gewichtsball")
        type("side_bend_45", "Seitliches Rumpfheben an der 45°-Bank", "45° side bend", "free|Seitliches Rumpfheben an der 45°-Bank")
        type("dragon_flag", "Dragon Flag", "Dragon flag", "body|Dragon Flag")
        type("neck_isometric", "Isometrische Nackenübung", "Isometric neck exercise", "body|Isometrische Nackenübung")
    }

    /** Unterschiede, die beim Zerlegen des Namens wegfallen (Text in Klammern), als Zusatz der Ausführung. */
    private val NAME_PARTS: List<Pair<String, String>> = listOf(
        "(ausfallschritt-variante)" to "Ausfallschritt-Variante", "(kniebeuge-variante)" to "Kniebeuge-Variante", "(dreiviertel)" to "Dreiviertel",
        "(clean-griff)" to "Clean-Griff", "(pull-through)" to "Pull-Through", "(fortgeschritten)" to "Fortgeschritten", "zwei kettlebells" to "Zwei Kettlebells",
        "langstange" to "Lange Stange",
    )
    /** Hier ist "stehend" ein Unterschied, sonst ist es die normale Ausführung. */
    private val STANDING_TYPES = setOf("concentration_curl", "cable_crunch", "overhead_press", "neck_press")
    private val IMPLEMENTS = setOf("Langhantel", "Kurzhantel", "SZ-Stange", "Kettlebell", "Multipresse", "Kabelzug", "Körpergewicht", "Zusatzgewicht", "Hantelscheibe")

    /** Zusätze zu Armen und Beinen; sie stehen am Ende der Ausführung, damit gleiche Ausführungen gleich heißen. */
    val LIMBS = listOf("Einarmig", "Beidarmig", "Abwechselnd", "Einbeinig")

    /** Eigene Varianten aus der englischen App tragen englische Zusätze; verglichen wird immer der deutsche Wert. */
    private val CANONICAL = mapOf(
        "barbell" to "Langhantel", "dumbbell" to "Kurzhantel", "ez bar" to "SZ-Stange", "kettlebell" to "Kettlebell", "cable" to "Kabelzug", "single-arm" to "Einarmig",
        "both arms" to "Beidarmig", "alternating" to "Abwechselnd", "single-leg" to "Einbeinig",
    )

    /** Neutrale Maschinenübungen, deren Name schon eine besondere Ausführung (oder einen anderen Typ) meint. */
    private val MACHINE_NEUTRAL: Map<String, Pair<String?, String>> = mapOf(
        "beinpresse mit enger stellung" to (null to "Enge Stellung"),
        "wadenpresse an der beinpresse" to ("calf_press" to ""),
        "beinstrecker einbeinig" to (null to "Einbeinig"),
        "hackenschmidt-kniebeugen mit enger stellung" to (null to "Enge Stellung"),
        "liegende kniebeuge an der maschine" to (null to "Liegend"),
        "stuhl-kniebeuge" to (null to "Stuhl-Kniebeuge"),
    )

    /** Ausführungen (Typ und deutscher Wert), die die App nicht von sich aus zum Anlegen anbietet. Schon angelegte bleiben erhalten. */
    private val NOT_OFFERED = setOf(
        // Beim Crossover hält jede Hand ihren eigenen Griff.
        "cable_cross" to "Gerade Stange", "cable_cross" to "SZ-Stange", "cable_cross" to "Seil", "cable_cross" to "V-Griff", "cable_cross" to "Einzelgriff",
        "chest_press" to "Liegend", "incline_flyes" to "Abwechselnd", "floor_press" to "SZ-Stange",
        // Immer ein Bein, und die Stange ist am Gerät bzw. im Landmine-Halter eine Langhantel.
        "machine:multi_hip" to "Einbeinig", "hip_adduction" to "Einbeinig", "rollout" to "SZ-Stange", "free:landmine180er" to "SZ-Stange", "free:rumpfdrehung" to "Kurzhantel",
        // Schon einarmig bzw. abwechselnd, oder beide Hände halten ein Gewicht.
        "external_rotation" to "Abwechselnd", "internal_rotation" to "Abwechselnd",
        "lateral_raise_cable" to "Gerade Stange", "lateral_raise_cable" to "SZ-Stange", "lateral_raise_cable" to "Seil", "lateral_raise_cable" to "V-Griff", "lateral_raise_cable" to "Einzelgriff",
        "cable:facepull" to "Seil", "cable:facepull" to "V-Griff", "cable:handgelenkcurlamkabelzug" to "Seil", "cable:handgelenkcurlamkabelzug" to "V-Griff",
        "concentration_curl" to "Einarmig", "front_lateral_raise" to "Abwechselnd", "get_up" to "Einarmig", "get_up" to "Abwechselnd", "free:renegaderow" to "Einarmig",
        "free:wechselseitigesseesawdrücken" to "Einarmig", "free:wechselseitigesseesawdrücken" to "Abwechselnd",
        "free:wippendrücken" to "Einarmig", "free:wippendrücken" to "Abwechselnd",
    )

    private val BARS = setOf("Langhantel", "SZ-Stange")
    private val HAND_WEIGHTS = setOf("Kurzhantel", "Kettlebell")
    /** Übungen mit Kurzhantel oder Kettlebell, die auch mit einer Stange üblich sind. */
    private val ALSO_WITH_BAR = setOf("split_squat", "jerk", "push_press", "free:thruster", "free:splitjerk", "free:splitsnatch", "free:überkopfkniebeugen", "free:plikniebeuge", "free:deadclean")
    /** Übungen mit Stange, die auch mit Kurzhantel oder Kettlebell üblich sind. */
    private val ALSO_WITH_HAND_WEIGHT = setOf(
        "jump_squat", "glute_bridge", "free:hipthrust", "free:rumänischeskreuzheben", "sumo", "free:dragcurl", "free:reversescottcurl", "free:seitlichesplitkniebeuge", "free:fingercurl",
        "free:powerclean", "free:umsetzenunddrücken", "rear_delt_row", "free:situpmitdrücken", "free:gestreckteshebenaufderschrägbank",
        "free:seitlicheskreuzheben", "free:kniendekniebeuge", "free:unterarmcurlhinterdemrücken",
    )
    /** Übungen, die es nur mit genau diesem Gewicht gibt: kein Gerätetausch und keine einarmige Fassung. */
    private val FIXED_WEIGHT = setOf(
        "free:achterschwung", "free:kettlebellhalo", "free:kettlebellhalomitüberkopfstrecken", "free:kettlebellpirateships",
        "free:bottomsupumsetzenausdemhang", "free:plyoliegestützeaufkettlebells", "cable:überkopfcurlamkabelzug",
    )

    /**
     * Wird [option] bei diesem Übungstyp als zusätzliche Ausführung angeboten? [existing]: Hantelarten, die es dort schon gibt.
     * Stange und einzelnes Gewicht sind nur austauschbar, wo beides üblich ist (kein Seitheben mit der Langhantel).
     */
    fun isOffered(typeKey: String, option: String, existing: Set<String> = emptySet()): Boolean = when {
        (typeKey to option) in NOT_OFFERED || typeKey in FIXED_WEIGHT -> false
        existing.isEmpty() -> true
        option in BARS -> existing.any { it in BARS } || typeKey in ALSO_WITH_BAR
        option in HAND_WEIGHTS -> existing.any { it in HAND_WEIGHTS } || typeKey in ALSO_WITH_HAND_WEIGHT
        else -> true
    }

    /** Zusätze, die nur den Normalfall beschreiben oder dasselbe wie ein anderer Zusatz meinen (Typ, Zusatz), und was stattdessen gilt. */
    private val SAME_AS: Map<Pair<String, String>, String?> = mapOf(
        ("oblique_crunch" to "Auf dem Boden") to null, ("rollout" to "Auf den Knien") to null, ("front_raise" to "Beidarmig") to null, ("kickback" to "Beidarmig") to null,
        ("front_squat" to "Clean-Griff") to null, ("spider_curl" to "Hohe Flachbank") to null, ("good_morning" to "Gestreckte Beine") to null,
        ("squat" to "Schnell") to null, ("squat" to "Tief") to null, ("squat" to "Plate Movers") to null, ("box_squat" to "Schnell") to null,
        ("overhead_press" to "Military Press") to null, ("shoulder_press" to "Sitzend") to null,
        // Immer ein Arm.
        ("lateral_raise_cable" to "Einarmig") to null, ("external_rotation" to "Einarmig") to null, ("internal_rotation" to "Einarmig") to null,
        ("glute_ham" to "Ohne Gerät") to "Am Boden", ("good_morning" to "Hängende Stange") to "Von den Safety-Pins",
    )

    private fun same(type: String, part: String, e: Equipment): List<String> = when {
        // Mit Kurzhanteln sitzt man beim Schulterdrücken normalerweise, mit Stange und Kettlebell steht man.
        type == "overhead_press" && part == (if (e == Equipment.DUMBBELL) "Sitzend" else "Stehend") -> emptyList()
        (type to part) in SAME_AS -> listOfNotNull(SAME_AS[type to part])
        else -> listOf(part)
    }

    /** Hauptbewegung der Typen mit mehreren Bewegungen; alle anderen heißen nach ihrer Bewegung. */
    private val MAIN_MOTIONS = setOf(
        "fly_straight", "crunch", "glute_kick", "high_row", "incline_press", "leg_press", "pulldown", "pulldown_front", "squat_machine", "tbar", "chest_press", "decline_press", "assist_dip_chin",
    )

    private fun optionOfMotion(motion: String): String =
        if (motion in MAIN_MOTIONS) "" else ExerciseGrouping.motionLabel(motion)?.replaceFirstChar { it.uppercase() }.orEmpty()

    /**
     * Ordnet eine Übung ein. [germanName] ist der deutsche Name (bei Seed-Übungen aus dem Katalog, sonst der eigene),
     * [pattern] das Bewegungsmuster bei Maschinen, [cableStation] ein Gerät mit Kabel und wechselbarem Griff,
     * [variantGrip] der Griff aus [VariantId]. [seed]: mitgelieferte Übung, ihr Name ist keine eigene Ausführung.
     */
    fun place(germanName: String, equipment: Equipment, pattern: String?, cableStation: Boolean, seed: Boolean, variantGrip: Grip? = null): ExercisePlace {
        val v = ExerciseGrouping.of(germanName, equipment, pattern)
        val neutral = if (v.baseKey.startsWith("machine:") && v.brand == null) MACHINE_NEUTRAL[germanName.trim().lowercase()] else null
        // Die Rudergeräte mit Kabel gehören zum Rudern am Kabelzug, nicht zu den Hebelgeräten.
        val member = if (pattern == "cable_row") "cable_row" to "" else members[v.baseKey]
        val key = neutral?.first ?: member?.first ?: v.baseKey
        val type = types[key]
        val handles = equipment == Equipment.CABLE || cableStation || key == "pullup" || v.brand != null
        val raw: List<String> = when {
            neutral != null -> listOf(neutral.second)
            // Griffzusatz im Gerätenamen ("Latziehen – Neutralgriff (RPL-5201)").
            v.brand != null -> v.brand.substringAfter(" – ", "").substringBeforeLast(" (").split(" · ")
            v.motion != null -> listOf(optionOfMotion(v.motion), member?.second.orEmpty()) + ownMachineParts(germanName, seed, type, v)
            else -> listOf(member?.second.orEmpty()) + v.variantLabel.split(" · ")
        }
        val lower = germanName.lowercase()
        val parts = raw.flatMap { it.split(" · ") }.map { it.trim() }.filter { it.isNotEmpty() && it != "Standard" }.map { CANONICAL[it.lowercase()] ?: it }
        val (parsed, rest) = Grip.split(parts, handles)
        val grip = if ("neutralgriff (breit)" in lower) parsed.copy(width = GripWidth.WIDE) else parsed
        val brand = v.brand?.let { if (grip.isEmpty) it else withoutGrip(it) }
        val labels = buildList {
            if (equipment == Equipment.SMITH_MACHINE && type != null) add("Multipresse")
            // Langhantel mit Bändern ist etwas anderes als nur ein Band.
            if (equipment == Equipment.BARBELL && "Band" in rest && rest.none { it in IMPLEMENTS }) add("Langhantel")
            addAll(rest)
            if (key in STANDING_TYPES && Regex("\\bstehend").containsMatchIn(lower) && "Military Press" !in rest) add("Stehend")
            if (type != null) NAME_PARTS.forEach { (text, part) -> if (text in lower) add(part) }
        }.flatMap { same(key, it, equipment) }.distinct().sortedBy { if (it in IMPLEMENTS) 0 else if (it in LIMBS) 2 else 1 }
        val base = labels.joinToString(" · ")
        val axes = if (brand != null || type != null) axesFor(key, equipment, pattern, cableStation, base) else GripAxes.NONE
        // Griffe ohne eigene Auswahl bleiben als Teil der Ausführung sichtbar.
        val inAxes = grip.within(axes)
        val extra = Grip(grip.width.takeIf { inAxes.width == null }, grip.hold.takeIf { inAxes.hold == null }, grip.handle.takeIf { inAxes.handle == null })
        val option = if (brand != null) "" else listOf(base, extra.germanText).filter { it.isNotEmpty() }.joinToString(" · ")
        val generic = if (v.motion == null || neutral != null) option else listOf(optionOfMotion(v.motion), member?.second.orEmpty()).filter { it.isNotEmpty() }.joinToString(" · ")
        return ExercisePlace(
            typeKey = key, typeName = type?.let { tr(it.de, it.en) }, fallbackName = v.baseName, option = option, brand = brand,
            motion = v.motion, grip = variantGrip?.within(axes) ?: inAxes, axes = axes, generic = if (brand != null) generic else option,
        )
    }

    /** Gerätename ohne den Griffzusatz nach " – ": dasselbe Gerät steht nur einmal in der Liste. */
    fun withoutGrip(device: String): String =
        if (" – " in device && !Grip.split(listOf(device.substringAfter(" – ").substringBeforeLast(" (")), true).first.isEmpty) {
            device.substringBefore(" – ") + " (" + device.substringAfterLast(" (")
        } else device

    /** Zusatz einer eigenen Maschinenübung: Text nach " – ", oder der ganze Name, wenn er etwas anderes ist als der Typ. */
    private fun ownMachineParts(name: String, seed: Boolean, type: Type?, v: ExerciseVariant): List<String> {
        if (seed) return emptyList()
        val dash = name.indexOf(" – ")
        val base = (if (dash >= 0) name.substring(0, dash) else name).trim()
        val known = listOfNotNull(type?.de, type?.en, v.baseName) + v.motion.orEmpty() +
            ExerciseGrouping.motionLabel(v.motion.orEmpty())?.let { "${v.baseName} ($it)" }.orEmpty()
        val extra = if (dash >= 0) name.substring(dash + 3).split(" · ") else emptyList()
        return (if (known.any { it.equals(base, ignoreCase = true) } || names(v.baseKey).any { it.equals(base, ignoreCase = true) }) emptyList() else listOf(base)) + extra
    }

    private fun names(baseKey: String): List<String> = ExerciseGrouping.machineNamesOf(baseKey)

    /** Hantel oder Station, mit der man die Übung macht (für die Kurzangabe in der Liste). */
    fun isImplement(part: String): Boolean = part in IMPLEMENTS

    /** Hantel oder Station einer Ausführung ("Langhantel · Ketten" wird "Langhantel"), leer = keine. Ein Band zählt nur ohne Hantel. */
    fun implementOf(option: String): String {
        val parts = option.split(" · ")
        return parts.filter { it in IMPLEMENTS }.ifEmpty { parts.filter { it == "Band" } }.joinToString(" · ")
    }

    /** Name eines Typs in beiden Sprachen, für die Suche. */
    fun searchNames(typeKey: String): List<String> = types[typeKey]?.let { listOf(it.de, it.en) }.orEmpty()

    internal val allNames: List<Pair<String, String>> get() = types.values.map { it.de to it.en }

    private val W = GripWidth.entries.toList()
    private val PULL = listOf(GripHold.OVER, GripHold.UNDER, GripHold.NEUTRAL)

    private val CABLE_HANDLES = mapOf(
        "upright_row" to listOf(GripHandle.STRAIGHT_BAR, GripHandle.EZ_BAR, GripHandle.ROPE),
        "front_raise" to listOf(GripHandle.STRAIGHT_BAR, GripHandle.ROPE, GripHandle.SINGLE),
        "reverse_curl" to listOf(GripHandle.STRAIGHT_BAR, GripHandle.EZ_BAR),
        "preacher_curl" to listOf(GripHandle.STRAIGHT_BAR, GripHandle.EZ_BAR, GripHandle.ROPE),
        "shrug" to listOf(GripHandle.STRAIGHT_BAR, GripHandle.SINGLE),
        "cable_crunch" to listOf(GripHandle.ROPE, GripHandle.STRAIGHT_BAR),
    )

    /** Sinnvolle Griffe: nur wo die Hände einen wählbaren Griff haben. */
    private fun axesFor(type: String, e: Equipment, pattern: String?, cableStation: Boolean, option: String): GripAxes {
        val barbell = e == Equipment.BARBELL || e == Equipment.SMITH_MACHINE
        val single = "Einarmig" in option
        val h = GripHandle.entries
        // Kabelzug bei Übungen, die es auch mit Hantel oder Maschine gibt: eigene Griffe zum Einhängen.
        if (e == Equipment.CABLE && !single) CABLE_HANDLES[type]?.let { return GripAxes(handles = it) }
        return when (type) {
            "lat_pulldown" -> when {
                e == Equipment.CABLE && single -> GripAxes(holds = PULL)
                e == Equipment.CABLE || cableStation -> GripAxes(W, PULL, h - GripHandle.EZ_BAR)
                // Hoist RPL-5201 hat mehrere feste Griffpaare; andere Hebelgeräte haben genau einen.
                pattern == "hoist_plate_pulldown" -> GripAxes(W, PULL)
                else -> GripAxes.NONE
            }
            "pullup" -> if (single) GripAxes(holds = PULL) else GripAxes(W, PULL + GripHold.MIXED, listOf(GripHandle.V_BAR))
            "cable_row" -> if (single) GripAxes(holds = PULL) else GripAxes(W, PULL, h - GripHandle.WIDE_BAR - GripHandle.EZ_BAR)
            "bench", "incline_bench", "decline_bench" -> when {
                barbell || e == Equipment.EZ_BAR -> GripAxes(W, listOf(GripHold.OVER, GripHold.UNDER))
                e == Equipment.DUMBBELL -> GripAxes(if (type == "bench" && option == "Kurzhantel") listOf(GripWidth.NARROW) else emptyList(), listOf(GripHold.OVER, GripHold.NEUTRAL))
                else -> GripAxes.NONE
            }
            "chest_press", "incline_press", "shoulder_press" -> if (e == Equipment.CABLE) GripAxes(holds = listOf(GripHold.OVER, GripHold.NEUTRAL)) else GripAxes.NONE
            "overhead_press", "decline_flyes" -> if (e == Equipment.DUMBBELL) GripAxes(holds = listOf(GripHold.OVER, GripHold.NEUTRAL)) else GripAxes.NONE
            "curl" -> if (barbell || e == Equipment.EZ_BAR) GripAxes(W) else GripAxes.NONE
            "cable_curl" -> if (option.isEmpty()) GripAxes(handles = listOf(GripHandle.STRAIGHT_BAR, GripHandle.EZ_BAR, GripHandle.ROPE, GripHandle.SINGLE)) else GripAxes.NONE
            "lying_cable_curl" -> if (option.isEmpty()) GripAxes(handles = ALL_HANDLES) else GripAxes.NONE
            "wrist_curl_bench", "wrist_curl_seated" -> GripAxes(holds = listOf(GripHold.OVER, GripHold.UNDER))
            "overhead_triceps" -> if (e == Equipment.DUMBBELL && "Sitzend" !in option) GripAxes(holds = listOf(GripHold.OVER, GripHold.UNDER)) else GripAxes.NONE
            "bent_row" -> when {
                barbell -> GripAxes(holds = listOf(GripHold.OVER, GripHold.UNDER))
                option == "Kurzhantel" -> GripAxes(holds = listOf(GripHold.OVER, GripHold.NEUTRAL))
                else -> GripAxes.NONE
            }
            "pushup" -> if (e != Equipment.BODYWEIGHT || single) GripAxes.NONE else GripAxes(W)
            "pushdown" -> if (single) GripAxes(holds = listOf(GripHold.OVER, GripHold.UNDER)) else
                GripAxes(holds = listOf(GripHold.OVER, GripHold.UNDER), handles = listOf(GripHandle.STRAIGHT_BAR, GripHandle.EZ_BAR, GripHandle.V_BAR, GripHandle.ROPE, GripHandle.SINGLE))
            "overhead_triceps_cable" -> if (single) GripAxes.NONE else GripAxes(handles = ALL_HANDLES)
            "straight_arm_pulldown" -> GripAxes(handles = listOf(GripHandle.STRAIGHT_BAR, GripHandle.ROPE))
            // Gym80 3095: das eine Trizepsgerät mit Kabel und Wechselgriffen.
            else -> if (pattern == "gym_overhead_triceps") GripAxes(handles = ALL_HANDLES) else GripAxes.NONE
        }
    }

    /** Griffstücke, die man im Neutralgriff hält. */
    private val NEUTRAL_HANDLES = setOf(GripHandle.V_BAR, GripHandle.ROPE, GripHandle.PARALLEL, GripHandle.MAG, GripHandle.SINGLE)

    /** Griffhaltung, die ohne Angabe gemeint ist, oder null, wenn [axes] sie nicht anbietet. */
    fun normalHold(typeKey: String, axes: GripAxes, handle: GripHandle?): GripHold? = when {
        typeKey.startsWith("wrist_curl") -> GripHold.UNDER
        GripHold.NEUTRAL in axes.holds && (if (handle == null) typeKey == "cable_row" || typeKey == "decline_flyes" else handle in NEUTRAL_HANDLES) -> GripHold.NEUTRAL
        else -> GripHold.OVER
    }.takeIf { it in axes.holds }

    /** [grip] ohne die Griffhaltung, die ohnehin gemeint ist: Beides ist dieselbe Übung. */
    fun normalized(typeKey: String, axes: GripAxes, grip: Grip): Grip = if (grip.hold != null && grip.hold == normalHold(typeKey, axes, grip.handle)) grip.copy(hold = null) else grip

    /** Name der normalen Variante, wo "Normal" neben den anderen nichts sagt (Bauchmaschine: "Sitzend" neben "Liegend"), sonst null. */
    fun normalVariant(typeKey: String, implement: String): String? = when (typeKey) {
        "machine:crunch" -> "Sitzend"
        "oblique_crunch" -> "Auf dem Boden"
        "overhead_press" -> if (implement == "Kurzhantel") "Sitzend" else "Stehend"
        else -> null
    }

    private val ALL_HANDLES = listOf(GripHandle.STRAIGHT_BAR, GripHandle.EZ_BAR, GripHandle.V_BAR, GripHandle.ROPE, GripHandle.SINGLE)

    /** Anzeigetext einer Ausführung; [full] ist der Übungsname für Teile ohne Übersetzung. */
    fun optionTitle(option: String, full: String): String {
        if (option.isEmpty()) return tr("Allgemein", "General")
        if (!AppLocale.isEnglish) return option
        val parts = option.split(" · ").map { p -> OPTION_EN[p.lowercase()] ?: ExerciseGrouping.displayLabel(p).takeIf { it != p || p == "Band" || p == "Kettlebell" } ?: Grip.split(listOf(p), true).first.text.ifEmpty { null } }
        return if (parts.any { it == null }) full else parts.joinToString(" · ")
    }

    private val OPTION_EN = mapOf(
        "multipresse" to "Smith machine", "kabelzug" to "Cable", "sitzend" to "Seated", "liegend" to "Lying", "schrägbank" to "Incline", "negativ" to "Decline", "stehend" to "Standing",
        "hände erhöht" to "Hands elevated", "füße erhöht" to "Feet elevated", "schlingentrainer" to "Suspension trainer", "ringe" to "Rings", "barren" to "Parallel bars", "zum nacken" to "Behind the neck",
        "bandunterstützung" to "Band-assisted", "seite zu seite" to "Side to side", "maschine mit unterstützung" to "Assisted machine", "erhöht" to "Elevated",
        "hinter dem rücken" to "Behind the back", "reverse-band" to "Reverse band", "trap-bar" to "Trap bar", "defizit" to "Deficit", "körpergewicht" to "Bodyweight", "enge stellung" to "Narrow stance",
        "weiter stand" to "Wide stance", "zur bank" to "To a bench", "rückwärts" to "Reverse", "rückwärts erhöht" to "Elevated reverse", "gehend" to "Walking", "gymnastikball" to "Exercise ball",
        "über kopf" to "Overhead", "von unten" to "Low", "tief" to "Full depth", "schnell" to "Speed", "schlitten" to "Sled", "hinter dem kopf" to "Behind the head", "crossover sitzend" to "Seated crossover",
        "arme angewinkelt, mit polstern" to "Bent arms, with pads", "mit getrennten griffen" to "Split handles", "stehend, radial" to "Standing, radial", "d.y.-rudern" to "D.Y. row", "steile schrägbank" to "Steep incline",
        "mit drehpunkt" to "Pivoting", "sitzend, hebel" to "Seated lever", "squat press" to "Squat press", "pendulum" to "Pendulum", "reverse v" to "Reverse V",
        "ohne brustauflage" to "Without chest support", "kniend" to "Kneeling", "einbeinig" to "Single-leg", "stuhl-kniebeuge" to "Chair squat", "gerade stange" to "Straight bar",
        "ausfallschritt-variante" to "Lunge style", "kniebeuge-variante" to "Squat style", "dreiviertel" to "Three-quarter", "clean-griff" to "Clean grip", "pull-through" to "Pull-through",
        "fortgeschritten" to "Advanced", "zwei kettlebells" to "Two kettlebells", "hebelmaschine" to "Lever machine", "board press" to "Board press", "pin press" to "Pin press",
        "military press" to "Military press", "bulgarisch" to "Bulgarian", "guillotine" to "Guillotine", "powerlifting" to "Powerlifting", "iron cross" to "Iron cross", "shotgun" to "Shotgun",
        "gewichtsball" to "Medicine ball", "ohne bank" to "Without a bench", "hoher zug" to "High pulley", "quer vor dem körper" to "Cross-body", "gebeugte arme" to "Bent arms", "gestreckte arme" to "Straight arms",
        "bauchroller" to "Ab roller", "mit kniehub" to "Knee raise", "von der bank" to "From a bench", "auf den knien" to "On knees", "am boden" to "On the floor", "hohe box" to "High box", "mit rotation" to "With rotation",
        "offene handfläche" to "Open palm", "lange stange" to "Long bar", "schlingen" to "Straps", "gestreckte beine" to "Straight legs", "hängende stange" to "Suspended bar", "plate movers" to "Plate movers",
        "zum brustbein (gironda)" to "To the sternum (Gironda)", "auf kurzhantel" to "On dumbbells", "füße auf dem gymnastikball" to "Feet on exercise ball", "speed-band" to "Speed band",
        "innerer bizeps" to "Inner biceps", "mit griff und kniebeuge" to "With handle and squat", "beckenheben" to "Hip raise", "auf der bank" to "On a bench",
    )
}
