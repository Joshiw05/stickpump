package de.gymtracker.core.machines

import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.ExerciseCategory
import de.gymtracker.core.model.Muscle

/**
 * Ordnet JEDER Übung eine eigene 2D-Animation zu: Geräte aus dem Katalog über ihr Bewegungsmuster,
 * alle anderen über Name, Equipment, Kategorie und Hauptmuskel. Es gibt immer ein Ergebnis.
 */
object MotionResolver {

    /**
     * Animation für eine Übung. [limbMode] erzwingt eine Variante (einarmig, abwechselnd, beidarmig),
     * auch wenn der Name nichts dazu sagt; ohne Angabe wird sie aus dem Namen (deutsch oder englisch) gelesen.
     */
    fun resolve(
        name: String,
        equipment: Equipment,
        category: ExerciseCategory = ExerciseCategory.STRENGTH,
        primary: List<Muscle> = emptyList(),
        machinePattern: String? = null,
        limbMode: LimbMode? = null,
    ): MotionSpec {
        val machine = machinePattern?.let { MotionLibrary.forPattern(it) }
        val base = machine ?: run {
            val id = patternFor(name, equipment, category, primary)
            val spec = withProp(MotionLibrary.forPattern(id) ?: MotionLibrary.all.getValue("squat"), equipment)
            withChains(spec, name, equipment).copy(bench = benchFromName(spec.bench, name.lowercase()), highlight = category != ExerciseCategory.CARDIO)
        }
        val smith = if (equipment == Equipment.SMITH_MACHINE && machine == null) withSmith(base) else base
        val mode = limbMode ?: limbModeOf(name) ?: return smith
        return withLimbMode(smith, mode, if (limbMode == null) limbOf(name) else null)
    }

    /** Langhantel "with Chains": Die Ketten hängen an der Stange und heben mit ihr vom Boden ab. */
    private fun withChains(spec: MotionSpec, name: String, equipment: Equipment): MotionSpec {
        if (equipment != Equipment.BARBELL || spec.view != MotionView.SIDE || !has(name.lowercase(), "chain") || spec.shapes.any { it.chain }) return spec
        val x = spec.handA.x + 2f
        return spec.copy(shapes = spec.shapes + listOf(
            MotionShape(ShapeKind.LINK, x, spec.floorY - 0.8f, 0f, 0f, Follow.HAND, 1.7f, chain = true, front = true),
            MotionShape(ShapeKind.DOT, x, spec.floorY - 1.2f, width = 1.7f, front = true), MotionShape(ShapeKind.DOT, x - 2.5f, spec.floorY - 0.9f, width = 1.3f, front = true),
        ))
    }

    /**
     * Smith-Maschine: Die Stange läuft in zwei senkrechten Führungsschienen. Gezeichnet werden Schienen, Kopfträger,
     * Fuß und ein Schlitten, der mit der Stange mitfährt; bei Drückbewegungen ist die Stangenbahn senkrecht.
     */
    fun withSmith(spec: MotionSpec): MotionSpec {
        val floor = spec.floorY
        fun line(x1: Float, y1: Float, x2: Float, y2: Float, w: Float) =
            MotionShape(ShapeKind.LINE, x1, y1, x2, y2, Follow.NONE, w)
        val hands = listOfNotNull(spec.handA, spec.handB, spec.handMid)
        val topHand = hands.minOf { it.y }
        // Oben bleibt die Schiene immer über der Stange; reicht das Bild nicht, läuft sie über den Rand hinaus.
        val railTop = topHand - 8f
        val capped = railTop >= 3f
        val top = if (capped) railTop else -6f
        if (spec.view == MotionView.FRONT) {
            val bar = listOf(line(10f, top, 10f, floor, 2.2f), line(90f, top, 90f, floor, 2.2f))
            return spec.copy(shapes = spec.shapes + bar + if (capped) listOf(line(10f, top, 90f, top, 2.0f)) else emptyList())
        }
        // Die Stange läuft in der Smith-Maschine senkrecht.
        val straight = kotlin.math.abs(spec.handA.x - spec.handB.x) <= 16f
        val bx = spec.handA.x
        val base = if (straight) spec.copy(
            handB = Pt(bx, spec.handB.y),
            handMid = spec.handMid?.let { Pt(bx, it.y) },
        ) else spec
        // Schienen hinter der Stange, Schlitten fährt senkrecht mit und reicht bis zur Stange.
        val rx = (bx - 6f).coerceIn(8f, 88f)
        val gear = buildList {
            add(line(rx, top, rx, floor, 2.4f)); add(line(rx + 3f, top, rx + 3f, floor, 1.2f))
            if (capped) add(line(rx - 5f, top, rx + 8f, top, 2.2f))
            add(line(rx - 7f, floor, rx + 10f, floor, 2.4f))
            add(MotionShape(ShapeKind.PAD, rx, spec.handA.y, bx + 0.5f, spec.handA.y, Follow.HAND_Y, 3.2f))
        }
        return base.copy(shapes = base.shapes + gear)
    }

    /** Variante setzen; [limb] null = die arbeitenden Gliedmaßen des Musters. */
    fun withLimbMode(spec: MotionSpec, mode: LimbMode, limb: Limb? = null): MotionSpec =
        spec.copy(limbMode = mode, modeLimb = limb ?: spec.modeLimb)

    /** Variante aus dem Übungsnamen (deutsch/englisch), null = Name sagt nichts dazu. */
    fun limbModeOf(name: String): LimbMode? {
        val n = name.lowercase()
        return when {
            has(n, *ALTERNATING_KEYS) -> LimbMode.ALTERNATING
            has(n, *SINGLE_ARM_KEYS) || has(n, *SINGLE_LEG_KEYS) -> LimbMode.SINGLE
            has(n, *BOTH_KEYS) -> LimbMode.BOTH
            else -> null
        }
    }

    /** Welche Gliedmaßen der Name meint (einarmig → Arm, einbeinig → Bein), sonst null. */
    fun limbOf(name: String): Limb? {
        val n = name.lowercase()
        return when {
            has(n, *SINGLE_LEG_KEYS) -> Limb.LEG
            has(n, *SINGLE_ARM_KEYS) -> Limb.ARM
            else -> null
        }
    }

    /** Braucht die Übung eine Bank bzw. einen Kasten als zusätzliches Gerät? */
    fun needsBench(spec: MotionSpec): Boolean = spec.bench != BenchType.NONE

    /**
     * Passt die Übung zum Gym? Ihr Equipment muss vorhanden sein, und freie Übungen, deren Animation eine Bank zeigt,
     * brauchen zusätzlich [Equipment.BENCH] (Maschinen haben ihren Sitz eingebaut).
     */
    fun fitsGym(
        name: String,
        equipment: Equipment,
        available: Set<Equipment>,
        category: ExerciseCategory = ExerciseCategory.STRENGTH,
        primary: List<Muscle> = emptyList(),
    ): Boolean {
        if (equipment !in available) return false
        if (Equipment.BENCH in available || equipment == Equipment.MACHINE) return true
        return !needsBench(resolve(name, equipment, category, primary))
    }

    /** Art der benötigten Bank ([BenchType.NONE] = keine). */
    fun benchFor(spec: MotionSpec): BenchType = spec.bench

    /** Flachbank-Muster mit "incline"/"decline" bzw. "Schrägbank"/"Negativ" im Namen brauchen die verstellte Bank. */
    private fun benchFromName(bench: BenchType, n: String): BenchType = when {
        bench != BenchType.FLAT -> bench
        has(n, "incline", "schrägbank", "schraegbank") -> BenchType.INCLINE
        has(n, "decline", "negativ") -> BenchType.DECLINE
        else -> bench
    }

    private val ALTERNATING_KEYS = arrayOf("abwechselnd", "alternierend", "alternating", "alternate", "see-saw", "seesaw")
    private val SINGLE_ARM_KEYS = arrayOf("einarmig", "einhändig", "one arm", "one-arm", "single arm", "single-arm", "1-arm")
    private val SINGLE_LEG_KEYS = arrayOf("einbeinig", "one leg", "one-leg", "single leg", "single-leg", "1-leg")
    private val BOTH_KEYS = arrayOf("beidarmig", "beidbeinig", "two-arm", "two arm", "both arms")

    /** Gewicht/Griff passend zum Equipment; Maschinenmuster behalten ihr eigenes Gerät. */
    fun withProp(spec: MotionSpec, equipment: Equipment): MotionSpec {
        // Gewicht steckt im Muster selbst; Kurzhantel und Kettlebell sind dort austauschbar.
        if (spec.space != null || spec.id.startsWith("side_bend") || spec.id.startsWith("windmill")) {
            val hand = when (equipment) { Equipment.DUMBBELL -> Prop.DUMBBELL; Equipment.KETTLEBELL -> Prop.KETTLEBELL; else -> null }
            return if (hand != null && spec.prop != Prop.NONE) spec.copy(prop = hand) else spec
        }
        if (spec.id == "biceps") return spec // eine Bizepsmaschine (Gym80), auch für die neutrale Übung
        if (spec.id in MACHINE_DRAWN) {
            // Maschinenmuster für Kabel/freie Gewichte: Gerät bleibt, Turm nur bei Maschine/Kabel.
            return if (equipment == Equipment.MACHINE || equipment == Equipment.CABLE) spec else spec.copy(stackX = null)
        }
        val prop = when (equipment) {
            Equipment.BARBELL, Equipment.SMITH_MACHINE -> Prop.BARBELL
            Equipment.EZ_BAR -> Prop.EZ_BAR
            Equipment.DUMBBELL -> Prop.DUMBBELL
            Equipment.KETTLEBELL -> Prop.KETTLEBELL
            Equipment.CABLE -> Prop.CABLE
            Equipment.BANDS -> Prop.BAND
            else -> Prop.NONE
        }
        val noProp = spec.id in NO_PROP
        // Kabelzug in der Seitenansicht: Turm mit Gewichtsstapel (links, wenn der Anker links liegt, sonst rechts).
        val tower = if (prop == Prop.CABLE && !noProp && spec.view == MotionView.SIDE) (if ((spec.cableAnchor?.x ?: 94f) < 50f) 9f else 92f)
            else if (prop == Prop.CABLE && !noProp) (if (spec.oblique) 75f else if ((spec.cableAnchor?.x ?: 30f) < 50f) 9f else 91f) else null
        return spec.copy(prop = if (noProp) spec.prop else prop, stackX = tower ?: spec.stackX, twinStack = prop == Prop.CABLE && !noProp && spec.view == MotionView.FRONT)
    }

    private val NO_PROP = setOf(
        "run", "treadmill_run", "treadmill_walk", "bike", "fan_bike", "recumbent_bike", "row_erg", "elliptical", "stepper", "step_mill", "jump_rope", "swim", "pushup", "pushup_hands_up", "pushup_feet_up", "pushup_ball", "pushup_dumbbell", "pushup_one_arm", "plank", "pullup", "dip_bars", "bench_dip", "stretch", "leg_raise", "floor_crunch", "floor_crunch_plate",
        "leg_raise_bench", "decline_crunch", "inverted_row", "bench_squat_goblet",
        "walk", "mountain_climber", "handstand_pushup", "hanging_leg_raise", "hanging_pike", "rollout", "rollout_bench", "reverse_crunch", "bent_knee_hip_raise", "leg_pull_in", "leg_pull_in_bench", "ball_pull_in", "dead_bug", "v_up", "cocoon", "back_ext_45", "superman",
        "situp", "situp_plate", "ball_slam", "leg_curl_slide", "leg_curl_ball", "scapular_pullup", "rope_climb", "muscle_up", "wrist_roller", "plate_hold", "glute_kick_standing", "glute_kick_cable", "hip_adduction_standing", "hip_flexion_standing",
    )

    /** Übungen, deren Name nicht verrät, welche Bewegung gemeint ist, oder die ein Stichwort unten falsch einordnen würde. */
    internal val BY_NAME: Map<String, String> = listOf(
        "rope_climb" to "rope climb|london bridges",
        "muscle_up" to "muscle up|kipping muscle up",
        "scapular_pullup" to "scapular pull-up",
        "good_morning" to "seated good mornings",
        "deadlift" to "jefferson squats",
        "kneeling_squat" to "kneeling squat|kneeling jump squat",
        "sissy_squat" to "weighted sissy squat",
        "front_squat" to "jerk dip squat",
        "jump_squat" to "freehand jump squat|weighted jump squat",
        "overhead_lunge" to "kettlebell turkish get-up (lunge style)",
        "split_squat_bench_bar" to "smith single-leg split squat",
        "leg_curl_slide" to "platform hamstring slides",
        "leg_curl_ball" to "ball leg curl",
        "kb_between_legs" to "kettlebell figure 8",
        "situp" to "sit-up",
        "situp_plate" to "weighted sit-ups - with bands",
        "situp_press" to "press sit-up",
        "windmill" to "kettlebell windmill|bent press",
        "windmill_double" to "double kettlebell windmill",
        "kb_halo" to "kettlebell halo",
        "kb_pirate" to "kettlebell pirate ships",
        "curl_lying" to "lying supine dumbbell curl",
        "cable_curl_high" to "high cable curls|overhead cable curl",
        "wrist_roller" to "wrist roller",
        "plate_hold" to "plate pinch|standing olympic plate hand squeeze",
        "thruster" to "kettlebell thruster|squat jerk",
        "snatch" to "clean and jerk|clean and press|one-arm kettlebell clean and jerk",
        "prone_front_raise" to "straight raises on incline bench",
        "prone_press" to "anti-gravity press",
        "prone_shrug" to "middle back shrug",
        "high_pull" to "kettlebell sumo high pull",
        "pushdown" to "cable one arm tricep extension",
        "pullup" to "gironda sternum chins|side to side chins",
        "handstand_pushup" to "handstand push-ups",
        "pushup" to "body-up|body tricep press",
        "side_plank" to "side bridge",
        "mountain_climber" to "mountain climbers",
        "ball_pull_in" to "exercise ball pull-in",
        "hanging_pike" to "hanging pike",
        "rollout" to "ab roller",
        "rollout_bench" to "barbell rollout from bench",
        "reverse_crunch" to "reverse crunch",
        "bent_knee_hip_raise" to "bent-knee hip raise",
        "leg_pull_in" to "leg pull-in",
        "leg_pull_in_bench" to "flat bench leg pull-in",
        "bicycle_crunch" to "air bike",
        "crunch_cross" to "cross-body crunch|elbow to knee",
        "heel_touch" to "alternate heel touchers",
        "side_crunch" to "oblique crunches|oblique crunches - on the floor",
        "side_jackknife" to "side jackknife",
        "decline_oblique_crunch" to "decline oblique crunch",
        "floor_crunch_plate" to "weighted crunches",
        "monster_walk" to "monster walk",
        "dead_bug" to "dead bug",
        "cocoon" to "cocoons",
        "cable_crunch" to "cable crunch|rope crunch",
        "side_bend_standing" to "dumbbell side bend",
        "ball_side_bend" to "weighted ball side bend",
        "landmine_180" to "landmine 180's",
        "spell_caster" to "spell caster",
        "wood_chop" to "standing cable wood chop|pallof press|pallof press with rotation",
        "cable_russian_twist" to "cable russian twists",
        "judo_flip" to "cable judo flip",
        "cable_lift" to "standing cable lift",
        "russian_twist" to "russian twist",
        "plate_twist" to "plate twist|kettlebell twist",
        "back_ext_45" to "hyperextensions with no hyperextension bench|weighted ball hyperextension",
        "superman" to "downward facing balance|superman",
        "deadlift" to "atlas stones|atlas stone trainer|keg load|sandbag load|tire flip|barbell hack squat",
        "pull_through" to "pull through|band good morning (pull through)",
        "glute_kick_standing" to "leg lift",
        "glute_kick_cable" to "one-legged cable kickback|hip extension with bands",
        "hip_adduction_standing" to "cable hip adduction",
        "hip_flexion_standing" to "hip flexion with band",
        "leg_curl_lying" to "prone manual hamstring",
        "overhead_squat" to "kettlebell turkish get-up (squat style)|overhead squat|one-arm overhead kettlebell squats|snatch balance|heaving snatch balance",
        "bench_guillotine" to "neck press",
        "bench" to "close-grip dumbbell press|close-grip ez-bar press",
        "around_worlds" to "around the worlds",
        "skull_crusher" to "jm press|tate press",
        "incline_bench" to "barbell incline shoulder raise|dumbbell incline shoulder raise",
        "front_raise" to "car drivers|battling ropes|single dumbbell raise",
        "overhead_press_standing" to "circus bell|log lift",
        "clean" to "rack delivery",
        "row_incline_bench" to "incline bench pull|straight bar bench mid rows",
        "upright_row" to "upright barbell row",
        "renegade_row" to "alternating renegade row",
        "bent_row" to "sled row",
        "triceps_overhead_standing" to "sled overhead triceps extension",
        "reverse_fly_bent" to "sled reverse flye|bent over low-pulley side lateral|lying one-arm lateral raise|bent over dumbbell rear delt raise with head on bench|dumbbell lying one-arm rear lateral raise|" +
            "dumbbell lying rear lateral raise|lying rear delt raise|reverse flyes|reverse flyes with external rotation|seated bent-over rear delt raise",
        "wrist_curl" to "cable wrist curl|finger curls|dumbbell lying pronation|dumbbell lying supination|wrist rotations with straight bar|standing palms-up barbell behind the back wrist curl",
        "spider_curl" to "spider curl|barbell curls lying against an incline|dumbbell prone incline curl|lying high bench barbell curl",
        "straight_arm_pulldown" to "cable incline pushdown",
        "ball_slam" to "one-arm medicine ball slam|medicine ball slam",
        "external_rotation" to "external rotation|external rotation with band|external rotation with cable",
        "internal_rotation" to "cable internal rotation|internal rotation with band",
    ).flatMap { (id, names) -> names.split('|').map { it to id } }.toMap()

    /** Muster, die ihr Gerät selbst zeichnen (aus dem Gerätekatalog). */
    private val MACHINE_DRAWN: Set<String> by lazy { MotionLibrary.all.keys - FreeMotions.build().map { it.id }.toSet() }

    /**
     * Eigene Übungen tragen oft nur einen deutschen Namen (kein englisches Original): die wichtigsten deutschen Begriffe
     * werden um ihr englisches Gegenstück ergänzt, damit dieselben Regeln greifen.
     */
    internal fun englishHints(n: String): String {
        val extra = buildString {
            if ("schulterdrück" in n || "schulterpresse" in n) append(" shoulder press")
            if ("bankdrück" in n) append(" bench press")
            if ("stehend" in n) append(" standing")
            if ("sitzend" in n) append(" seated")
            if ("seitheben" in n) append(" lateral raise")
            if ("frontheben" in n) append(" front raise")
            if ("latzug" in n || "latziehen" in n) append(" pulldown")
            if ("aufrechtes rudern" in n) append(" upright row") else if ("rudern" in n) append(" row")
            if ("kabelzug" in n || "kabel" in n) append(" cable")
        }
        return n + extra
    }

    private fun has(n: String, vararg keys: String) = keys.any { it in n }

    fun patternFor(name: String, equipment: Equipment, category: ExerciseCategory, primary: List<Muscle>): String {
        val n = englishHints(name.lowercase())
        val machine = equipment == Equipment.MACHINE
        val cable = equipment == Equipment.CABLE || "kabelzug" in n
        when (category) {
            ExerciseCategory.CARDIO -> return when {
                has(n, "recumbent", "liegeergometer", "liegerad") -> "recumbent_bike"
                has(n, "fan bike", "air bike", "assault") -> "fan_bike"
                has(n, "bike", "bicycl", "cycl", "spinning", "fahrrad", "radfahren", "ergometer") -> "bike"
                has(n, "row") -> "row_erg"
                has(n, "elliptical", "crosstrainer") -> "elliptical"
                has(n, "step mill", "stepmill", "treppe") -> "step_mill"
                has(n, "stair", "stepper") -> "stepper"
                has(n, "rope", "seilspring") -> "jump_rope"
                has(n, "swim", "schwimm") -> "swim"
                has(n, "treadmill", "laufband") -> if (has(n, "walk", "gehen")) "treadmill_walk" else "treadmill_run"
                has(n, "walk", "gehen", "spazier", "wander") && !has(n, "run", "lauf") -> "walk"
                else -> "run"
            }
            ExerciseCategory.STRETCHING -> return "stretch"
            else -> Unit
        }
        BY_NAME[name.lowercase().trim()]?.let { return it }
        val bar = if (equipment == Equipment.BARBELL || equipment == Equipment.EZ_BAR || equipment == Equipment.SMITH_MACHINE) "_bar" else ""
        return when {
            has(n, "dragon flag", "dragonflag", "dragonfly", "dragon fly") -> when {
                has(n, "tuck", "angewinkelt") -> "dragon_flag_tuck"
                has(n, "one leg", "single leg", "ein bein", "einbein") -> "dragon_flag_one_leg"
                has(n, "negativ") -> "dragon_flag_negative"
                else -> "dragon_flag"
            }
            has(n, "hyperextension side bend", "rumpfheben") -> when {
                has(n, "plate", "scheibe") -> "side_bend_45_plate"
                has(n, "dumbbell", "kurzhantel") -> "side_bend_45_db"
                else -> "side_bend_45"
            }
            has(n, "farmer", "carry", "yoke", "walk", "sled", "suitcase") && !has(n, "lunge") -> "carry"
            has(n, "calf press") -> "calf_press"
            has(n, "leg press") -> "leg_press"
            has(n, "hack squat") -> "hack"
            has(n, "box squat") -> if (has(n, "chain")) "box_squat_chains" else "box_squat"
            has(n, "squat to a bench", "squat to bench") -> when {
                has(n, "goblet") -> "bench_squat_goblet"
                has(n, "front") -> "bench_squat_front"
                has(n, "dumbbell") -> "bench_squat_db"
                else -> "bench_squat"
            }
            has(n, "goblet") && has(n, "bench", "box") -> "bench_squat_goblet"
            has(n, "step-up", "step up", "stepup") -> "step_up" + bar
            has(n, "bulgarian", "rear foot elevated", "rear-foot elevated") -> "split_squat_bench" + bar
            has(n, "front squat", "goblet", "zercher") || (has(n, "front") && has(n, "squat")) -> "front_squat"
            has(n, "pistol") -> "pistol_squat" + bar
            has(n, "lunge", "split squat", "step-up", "step up", "stepup", "bulgarian") -> "lunge" + bar
            has(n, "squat") -> when {
                machine -> "squat_machine"
                equipment == Equipment.DUMBBELL || equipment == Equipment.KETTLEBELL -> "squat_db"
                else -> "squat"
            }
            has(n, "good morning", "good-morning") -> "good_morning"
            has(n, "romanian", "stiff-leg", "stiff leg", "rdl") -> "rdl"
            has(n, "swing") -> "kb_swing"
            has(n, "snatch") && !has(n, "deadlift", "pull", "shrug") -> "snatch"
            has(n, "clean") && !has(n, "deadlift", "pull", "shrug") -> "clean"
            has(n, "deadlift", "rack pull", "clean", "snatch", "power pull") || (has(n, "high pull") && !has(n, "pulley")) -> "deadlift"
            has(n, "hip thrust") -> "hip_thrust"
            has(n, "glute bridge", "butt lift", "hip lift", "hip raise", "bridge") && !has(n, "ab ") -> "glute_bridge"
            has(n, "calf", "calves", "heel raise", "toe raise") -> when {
                has(n, "seated") && !machine -> "calf_seated_free"
                has(n, "seated") -> "calf_seated"
                else -> "calf_standing"
            }
            has(n, "leg extension") -> "leg_ext"
            has(n, "leg curl", "hamstring curl") -> when {
                has(n, "seated") -> "leg_curl_seated"
                has(n, "standing") -> "leg_curl_standing"
                else -> "leg_curl_lying"
            }
            has(n, "reverse hyper") -> "glute_ham"
            has(n, "glute ham", "glute-ham", "nordic") -> "ghr"
            has(n, "abduct") -> "abductor"
            has(n, "adduct") -> "adductor"
            has(n, "kickback", "kick back", "donkey kick", "glute kick") ->
                if (Muscle.TRICEPS in primary || has(n, "tricep")) "kickback" else "glute_kick"
            has(n, "front") && has(n, "raise") -> "front_raise"
            has(n, "push-up", "pushup", "push up", "press-up") -> when {
                has(n, *SINGLE_ARM_KEYS) -> "pushup_one_arm"
                has(n, "exercise ball", "gymnastikball") -> "pushup_ball"
                has(n, "incline", "hände erhöht") -> "pushup_hands_up"
                has(n, "decline", "feet elevated", "füße erhöht") -> "pushup_feet_up"
                has(n, "dumbbell", "kurzhantel") -> "pushup_dumbbell"
                else -> "pushup"
            }
            has(n, "plank", "bridge") -> "plank"
            has(n, "bench dip", "dips - bench", "bank-dip", "bankdip") -> "bench_dip"
            has(n, "dip") -> if (machine) "dip" else "dip_bars"
            has(n, "pullover") -> if (machine) "pullover" else "pullover_bench"
            has(n, "inverted row", "bodyweight mid row", "suspended row") -> "inverted_row"
            has(n, "pull-up", "pullup", "pull up", "chin-up", "chinup", "chin up", "muscle up", "mixed grip chin") -> if (machine) "assist_dip_chin" else "pullup"
            has(n, "pulldown", "pull-down", "pull down") -> if (has(n, "straight-arm", "straight arm")) "straight_arm_pulldown" else "pulldown"
            has(n, "face pull") -> "face_pull"
            has(n, "upright row") -> "upright_row"
            has(n, "t-bar") || " $n".contains(" t bar") -> "tbar"
            has(n, "row") && has(n, "incline", "chest supported", "chest-supported", "prone", "lying") && !cable && !machine -> "row_incline_bench"
            has(n, "row") && (equipment == Equipment.DUMBBELL || equipment == Equipment.KETTLEBELL) && has(n, "one-arm", "one arm", "single-arm", "single arm") &&
                !has(n, "renegade", "long bar") -> "row_bench"
            has(n, "upright cable row") -> "upright_row"
            has(n, "row") -> when {
                machine && has(n, "high row", "hohes rudern") -> "high_row"
                machine -> "row_seated"
                has(n, "kneeling") && has(n, "high pulley") -> "cable_row_high_kneeling"
                has(n, "rear-delt", "rear delt", "to neck") && !has(n, "dumbbell", "barbell") -> "cable_row_rear_delt"
                has(n, "seated", "cable", "low pulley", "elevated") || cable -> "cable_row"
                has(n, "high") -> "high_row"
                else -> "bent_row"
            }
            has(n, "shrug") -> "shrug"
            has(n, "rear delt", "reverse fly", "reverse flye", "reverse machine fly", "rear lateral", "back fly", "back flye") -> "rear_delt"
            has(n, "iron cross") -> "iron_cross"
            has(n, "crossover", "cross over") -> if (has(n, "low cable", "von unten")) "cable_cross_low" else "cable_cross"
            has(n, "pec deck", "with pads", "polster") -> "fly"
            has(n, "butterfly") && equipment == Equipment.MACHINE -> "fly_straight"
            has(n, "fly", "flye", "butterfly") ->
                when {
                    machine -> "fly"
                    has(n, "incline") -> if (has(n, "twist") && equipment == Equipment.DUMBBELL) "fly_incline_twist" else "fly_incline"
                    has(n, "decline") -> "fly_decline"
                    has(n, "bench", "lying") || equipment == Equipment.DUMBBELL || equipment == Equipment.KETTLEBELL -> "fly_bench"
                    else -> "fly"
                }
            has(n, "lateral raise", "side lateral", "deltoid raise", "side raise", "lateral") -> when {
                machine -> "lateral_raise"
                has(n, "seated") -> "lateral_raise_seated"
                cable -> "lateral_raise_cable"
                else -> "lateral_raise_standing"
            }
            has(n, "front raise", "front cable raise", "front plate raise", "front two-dumbbell") -> "front_raise"
            has(n, "pushdown", "push-down", "pressdown") -> "pushdown"
            has(n, "skull", "lying tricep", "lying close-grip barbell triceps", "lying dumbbell tricep", "lying triceps", "decline ez bar triceps",
                "decline dumbbell triceps", "triceps press to chin") || (has(n, "incline") && has(n, "tricep")) -> if (machine) "triceps" else "skull_crusher"
            has(n, "french", "overhead tricep", "overhead extension", "triceps extension", "tricep extension", "triceps press") -> when {
                machine -> "triceps"
                has(n, "bent-over", "bent over") -> "kickback"
                has(n, "seated") || (has(n, "triceps press") && !has(n, "standing")) -> "triceps_overhead"
                else -> "triceps_overhead_standing"
            }
            has(n, "wrist curl") && has(n, "seated", "bench") -> "wrist_curl"
            has(n, "curl") && has(n, "lying") && cable -> if (has(n, "high pulley")) "cable_curl_lying_high" else "cable_curl_lying"
            has(n, "curl") && has(n, "preacher") -> if (machine) "biceps" else "preacher_curl"
            has(n, "curl") && has(n, "concentration") -> "concentration_curl"
            has(n, "curl") && has(n, "incline") && !has(n, "prone", "over incline") -> "incline_curl"
            has(n, "curl") && has(n, "seated") && !cable -> "curl_seated"
            has(n, "curl") -> if (machine) "biceps" else "curl"
            has(n, "chain") && has(n, "bench press") && !machine && !cable -> "bench_chains"
            has(n, "standing") && cable && has(n, "chest press", "press") && !has(n, "shoulder", "overhead") -> "cable_press_standing"
            has(n, "incline") && has(n, "press", "bench") ->
                if (machine) "incline_press" else if (cable) "incline_cable_press" else "incline_bench"
            has(n, "decline") && has(n, "press", "bench") -> if (machine) "decline_press" else "bench_decline"
            has(n, "floor press") -> "floor_press"
            !machine && !cable && has(n, "guillotine") -> "bench_guillotine"
            !machine && !cable && has(n, "pin press") -> "bench_pin"
            !machine && !cable && has(n, "board press") -> "bench_board"
            has(n, "bench press", "board press", "chest press", "pin press", "close-grip press", "close grip press") ->
                if (machine) "chest_press" else "bench"
            has(n, "shoulder press", "military", "overhead press", "arnold", "push press", "jerk", "press behind", "seated press", "standing press", "bradford") ->
                overhead(n, equipment, machine)
            has(n, "decline") && has(n, "crunch", "sit-up", "situp", "sit up") -> "decline_crunch"
            has(n, "crunch", "sit-up", "situp", "sit up", "jackknife", "v-up", "toe touch", "roll-out", "rollout", "ab wheel") ->
                if (has(n, "roll-out", "rollout", "ab wheel")) "rollout" else
                if (machine || cable) "crunch" else "floor_crunch"
            has(n, "bench") && has(n, "leg raise", "leg pull-in", "knee raise") -> "leg_raise_bench"
            has(n, "hanging") && has(n, "leg", "knee", "pike") -> "hanging_leg_raise"
            has(n, "leg raise", "knee raise", "knee tuck", "flutter", "scissor", "leg lift", "hanging") -> "leg_raise"
            has(n, "twist", "wood chop", "woodchop", "rotation", "oblique", "side bend", "pallof", "windmill", "russian") -> "rotary"
            has(n, "hyperextension", "back extension", "superman", "back raise") -> if (machine) "low_back" else "back_ext_45"
            has(n, "neck") -> "neck"
            has(n, "extension") && Muscle.QUADS in primary -> "leg_ext"
            has(n, "press") && Muscle.CHEST in primary -> if (machine) "chest_press" else "bench"
            has(n, "press") && primary.any { it.region == de.gymtracker.core.model.BodyRegion.SHOULDERS } -> overhead(n, equipment, machine)
            else -> byMuscle(primary.firstOrNull(), machine)
        }
    }

    /** Schulterdrücken: sitzend auf der Bank mit Lehne oder stehend ohne Bank. */
    private fun overhead(n: String, equipment: Equipment, machine: Boolean): String = when {
        machine -> "shoulder_press"
        has(n, "seated", "arnold") -> "overhead_press"
        has(n, "standing", "push press", "jerk", "military", "behind the neck", "bradford") -> "overhead_press_standing"
        equipment == Equipment.DUMBBELL || equipment == Equipment.CABLE -> "overhead_press"
        else -> "overhead_press_standing"
    }

    private fun byMuscle(m: Muscle?, machine: Boolean): String = when (m) {
        Muscle.CHEST -> if (machine) "chest_press" else "bench"
        Muscle.LATS -> "pulldown"
        Muscle.UPPER_BACK -> if (machine) "row_seated" else "bent_row"
        Muscle.TRAPS -> "shrug"
        Muscle.LOWER_BACK -> if (machine) "low_back" else "back_ext_45"
        Muscle.FRONT_DELTS -> "overhead_press_standing"
        Muscle.SIDE_DELTS -> "lateral_raise_standing"
        Muscle.REAR_DELTS -> "rear_delt"
        Muscle.NECK -> "neck"
        Muscle.BICEPS, Muscle.FOREARMS -> "curl"
        Muscle.TRICEPS -> "pushdown"
        Muscle.ABS -> "floor_crunch"
        Muscle.QUADS -> if (machine) "leg_press" else "squat"
        Muscle.HAMSTRINGS -> "rdl"
        Muscle.GLUTES -> "hip_thrust"
        Muscle.ADDUCTORS -> "adductor"
        Muscle.ABDUCTORS -> "abductor"
        Muscle.CALVES -> "calf_standing"
        null -> "squat"
    }
}
