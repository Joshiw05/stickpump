package de.gymtracker.core.generator

import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.ForceType
import de.gymtracker.core.model.Mechanic
import de.gymtracker.core.i18n.tr
import de.gymtracker.core.model.Muscle

/** Bewegungsmuster bzw. Übungsslot, aus dem der Generator Trainingstage baut. */
enum class MovementPattern(val label: String, val compound: Boolean) {
    SQUAT(tr("Kniebeuge-Muster", "Squat pattern"), true),
    HINGE(tr("Hüftstreckung", "Hip hinge"), true),
    SINGLE_LEG(tr("Einbeinig", "Single-leg"), true),
    HORIZONTAL_PUSH(tr("Drücken horizontal", "Horizontal press"), true),
    INCLINE_PUSH(tr("Schrägbankdrücken", "Incline press"), true),
    VERTICAL_PUSH(tr("Drücken vertikal", "Vertical press"), true),
    HORIZONTAL_PULL(tr("Rudern", "Row"), true),
    VERTICAL_PULL(tr("Ziehen vertikal", "Vertical pull"), true),
    CHEST_ISO(tr("Brust isoliert", "Chest isolation"), false),
    SIDE_DELT(tr("Seitheben", "Lateral raise"), false),
    REAR_DELT(tr("Hintere Schulter", "Rear delts"), false),
    BICEPS(tr("Bizeps", "Biceps"), false),
    TRICEPS(tr("Trizeps", "Triceps"), false),
    QUAD_ISO(tr("Beinstrecker", "Leg extension"), false),
    HAM_CURL(tr("Beinbeuger", "Leg curl"), false),
    GLUTE(tr("Gesäß", "Glutes"), false),
    ADDUCTOR(tr("Adduktoren", "Adductors"), false),
    CALVES(tr("Waden", "Calves"), false),
    ABS(tr("Bauch", "Abs"), false),
    TRAPS(tr("Trapez", "Traps"), false),
}

/** Übung, aus der der Generator wählen darf (bereits nach Gym-Equipment gefiltert). */
data class CandidateExercise(
    val id: Long,
    val externalId: String?,
    val name: String,
    val equipment: Equipment,
    val mechanic: Mechanic?,
    val force: ForceType?,
    val primary: List<Muscle>,
    val secondary: List<Muscle>,
    val isCustom: Boolean = false,
    /** Name für die Schlüsselwort-Einordnung (englischer Originalname); Anzeige bleibt `name`. */
    val matchName: String = name,
)

/**
 * Zuordnung Übung → Bewegungsmuster und Rangfolge innerhalb eines Musters.
 * Kuratierte Listen (IDs aus free-exercise-db) sorgen dafür, dass gängige Grundübungen gewählt werden;
 * eigene oder nicht gelistete Übungen werden heuristisch eingeordnet und nur nachrangig genutzt.
 */
object PatternCatalog {

    val curated: Map<MovementPattern, List<String>> = mapOf(
        MovementPattern.SQUAT to listOf(
            "Barbell_Squat", "Front_Barbell_Squat", "Hack_Squat", "Leg_Press", "Smith_Machine_Squat", "Goblet_Squat", "Dumbbell_Squat", "Barbell_Full_Squat",
        ),
        MovementPattern.HINGE to listOf(
            "Romanian_Deadlift", "Barbell_Deadlift", "Stiff-Legged_Barbell_Deadlift", "Barbell_Hip_Thrust", "Good_Morning", "Sumo_Deadlift", "Stiff-Legged_Dumbbell_Deadlift",
        ),
        MovementPattern.SINGLE_LEG to listOf(
            "Split_Squat_with_Dumbbells", "Dumbbell_Lunges", "Barbell_Walking_Lunge", "Dumbbell_Step_Ups",
        ),
        MovementPattern.HORIZONTAL_PUSH to listOf(
            "Barbell_Bench_Press_-_Medium_Grip", "Dumbbell_Bench_Press", "Machine_Bench_Press", "Leverage_Chest_Press",
            "Smith_Machine_Bench_Press", "Dips_-_Chest_Version", "Pushups",
        ),
        MovementPattern.INCLINE_PUSH to listOf(
            "Incline_Dumbbell_Press", "Barbell_Incline_Bench_Press_-_Medium_Grip", "Hammer_Grip_Incline_DB_Bench_Press",
        ),
        MovementPattern.VERTICAL_PUSH to listOf(
            "Standing_Military_Press", "Seated_Dumbbell_Press", "Dumbbell_Shoulder_Press", "Leverage_Shoulder_Press",
        ),
        MovementPattern.HORIZONTAL_PULL to listOf(
            "Bent_Over_Barbell_Row", "Seated_Cable_Rows", "One-Arm_Dumbbell_Row", "T-Bar_Row_with_Handle",
            "Leverage_High_Row", "Bent_Over_Two-Dumbbell_Row", "Dumbbell_Incline_Row", "Inverted_Row",
        ),
        MovementPattern.VERTICAL_PULL to listOf(
            "Pullups", "Wide-Grip_Lat_Pulldown", "Close-Grip_Front_Lat_Pulldown", "Chin-Up", "Leverage_Iso_Row",
        ),
        MovementPattern.CHEST_ISO to listOf("Cable_Crossover", "Butterfly", "Dumbbell_Flyes"),
        MovementPattern.SIDE_DELT to listOf("Side_Lateral_Raise", "Cable_Seated_Lateral_Raise", "Lateral_Raise_-_With_Bands"),
        MovementPattern.REAR_DELT to listOf(
            "Face_Pull", "Reverse_Machine_Flyes", "Reverse_Flyes", "Seated_Bent-Over_Rear_Delt_Raise", "Dumbbell_Lying_Rear_Lateral_Raise",
        ),
        MovementPattern.BICEPS to listOf(
            "Barbell_Curl", "Dumbbell_Bicep_Curl", "Incline_Dumbbell_Curl", "Hammer_Curls", "Preacher_Curl", "Cable_Hammer_Curls_-_Rope_Attachment",
        ),
        MovementPattern.TRICEPS to listOf(
            "Triceps_Pushdown", "EZ-Bar_Skullcrusher", "Cable_Rope_Overhead_Triceps_Extension", "Triceps_Pushdown_-_Rope_Attachment",
            "Standing_Dumbbell_Triceps_Extension", "Dips_-_Triceps_Version", "Close-Grip_Barbell_Bench_Press", "Bench_Dips",
        ),
        MovementPattern.QUAD_ISO to listOf("Leg_Extensions"),
        MovementPattern.HAM_CURL to listOf("Lying_Leg_Curls", "Seated_Leg_Curl", "Glute_Ham_Raise", "Natural_Glute_Ham_Raise"),
        MovementPattern.GLUTE to listOf("Barbell_Hip_Thrust", "Thigh_Abductor", "Butt_Lift_Bridge"),
        MovementPattern.ADDUCTOR to listOf("Thigh_Adductor"),
        MovementPattern.CALVES to listOf("Standing_Calf_Raises", "Seated_Calf_Raise", "Calf_Press_On_The_Leg_Press_Machine", "Standing_Dumbbell_Calf_Raise"),
        MovementPattern.ABS to listOf("Cable_Crunch", "Hanging_Leg_Raise", "Ab_Roller", "Crunches", "Plank"),
        MovementPattern.TRAPS to listOf("Barbell_Shrug", "Dumbbell_Shrug"),
    )

    private val curatedIds: Set<String> by lazy { curated.values.flatten().toSet() }

    /** Anfängerfreundliche Wahl je Muster: geführte oder stabile Übungen mit wenig Technikanspruch. */
    val beginnerPreferred: Map<MovementPattern, List<String>> = mapOf(
        MovementPattern.SQUAT to listOf("Leg_Press", "Goblet_Squat", "Smith_Machine_Squat", "Hack_Squat", "Dumbbell_Squat"),
        MovementPattern.HINGE to listOf("Barbell_Hip_Thrust", "Stiff-Legged_Dumbbell_Deadlift", "Romanian_Deadlift", "Butt_Lift_Bridge"),
        MovementPattern.HORIZONTAL_PUSH to listOf("Machine_Bench_Press", "Leverage_Chest_Press", "Dumbbell_Bench_Press", "Smith_Machine_Bench_Press", "Pushups"),
        MovementPattern.INCLINE_PUSH to listOf("Incline_Dumbbell_Press", "Hammer_Grip_Incline_DB_Bench_Press"),
        MovementPattern.VERTICAL_PUSH to listOf("Leverage_Shoulder_Press", "Seated_Dumbbell_Press", "Dumbbell_Shoulder_Press"),
        MovementPattern.HORIZONTAL_PULL to listOf("Seated_Cable_Rows", "Leverage_High_Row", "One-Arm_Dumbbell_Row", "Dumbbell_Incline_Row"),
        MovementPattern.VERTICAL_PULL to listOf("Wide-Grip_Lat_Pulldown", "Close-Grip_Front_Lat_Pulldown", "Leverage_Iso_Row"),
        MovementPattern.CHEST_ISO to listOf("Butterfly", "Cable_Crossover", "Dumbbell_Flyes"),
        MovementPattern.SIDE_DELT to listOf("Side_Lateral_Raise", "Cable_Seated_Lateral_Raise"),
        MovementPattern.REAR_DELT to listOf("Reverse_Machine_Flyes", "Face_Pull", "Reverse_Flyes"),
        MovementPattern.BICEPS to listOf("Dumbbell_Bicep_Curl", "Preacher_Curl", "Hammer_Curls", "Barbell_Curl"),
        MovementPattern.TRICEPS to listOf("Triceps_Pushdown", "Triceps_Pushdown_-_Rope_Attachment", "Cable_Rope_Overhead_Triceps_Extension"),
        MovementPattern.QUAD_ISO to listOf("Leg_Extensions"),
        MovementPattern.HAM_CURL to listOf("Seated_Leg_Curl", "Lying_Leg_Curls"),
        MovementPattern.GLUTE to listOf("Barbell_Hip_Thrust", "Thigh_Abductor", "Butt_Lift_Bridge"),
        MovementPattern.ADDUCTOR to listOf("Thigh_Adductor"),
        MovementPattern.CALVES to listOf("Seated_Calf_Raise", "Calf_Press_On_The_Leg_Press_Machine", "Standing_Calf_Raises"),
        MovementPattern.ABS to listOf("Cable_Crunch", "Crunches", "Plank"),
        MovementPattern.TRAPS to listOf("Dumbbell_Shrug", "Barbell_Shrug"),
    )

    /** Technisch anspruchsvolle Übungen, die Anfängern nur ohne Alternative zugeteilt werden. */
    val advancedOnly: Set<String> = setOf(
        "Barbell_Squat", "Front_Barbell_Squat", "Barbell_Full_Squat", "Barbell_Deadlift", "Sumo_Deadlift", "Good_Morning",
        "Stiff-Legged_Barbell_Deadlift", "Barbell_Walking_Lunge", "Split_Squat_with_Dumbbells", "Dumbbell_Lunges",
        "Pullups", "Chin-Up", "Dips_-_Chest_Version", "Dips_-_Triceps_Version", "Standing_Military_Press",
        "Bent_Over_Barbell_Row", "T-Bar_Row_with_Handle", "Bent_Over_Two-Dumbbell_Row", "Inverted_Row",
        "Hanging_Leg_Raise", "Ab_Roller", "Glute_Ham_Raise", "Natural_Glute_Ham_Raise", "EZ-Bar_Skullcrusher",
        "Barbell_Bench_Press_-_Medium_Grip", "Barbell_Incline_Bench_Press_-_Medium_Grip", "Close-Grip_Barbell_Bench_Press",
    )

    private val advancedWords = listOf("snatch", "clean", "jerk", "olympic", "muscle up", "pistol", "deficit", "zercher", "jefferson", "overhead squat")

    fun isBeginnerFriendly(c: CandidateExercise): Boolean {
        if (c.externalId != null && c.externalId in advancedOnly) return false
        val n = c.matchName.lowercase()
        return advancedWords.none { it in n }
    }

    /** Für Kraft wird im Haupt-Hüftslot das klassische Kreuzheben bevorzugt. */
    val strengthHinge = listOf("Barbell_Deadlift", "Sumo_Deadlift", "Romanian_Deadlift")

    private val penaltyWords = listOf(
        "band", "ball", "bosu", "kettlebell", "chain", "suspended", "partner", "isometric", "one leg", "single leg",
        "one arm", "one-arm", "alternating", "with bands", "stability", "jump", "sled", "towel", "kneeling",
        "manual", "flutter", "kick", "plyo", "pistol", "handstand", "clock", "side plank", "single-arm", "gorilla", "single-leg",
    )

    /** Rangwert einer Übung für ein Muster (höher = besser), null wenn sie nicht passt. */
    fun score(c: CandidateExercise, pattern: MovementPattern, prefer: List<String> = emptyList()): Int? {
        val id = c.externalId
        if (id != null) {
            prefer.indexOf(id).takeIf { it >= 0 }?.let { return 2000 - it * 10 }
            curated[pattern]?.indexOf(id)?.takeIf { it >= 0 }?.let { return 1000 - it * 10 }
            // Kuratierte Übungen nur in ihren kuratierten Mustern einsetzen.
            if (id in curatedIds) return null
        }
        if (pattern !in heuristicPatterns(c)) return null
        val n = c.matchName.lowercase()
        val base = if (c.isCustom) 400 else 200
        return base - penaltyWords.count { it in n } * 50 - n.length
    }

    /** Muster, die eine Übung ohne kuratierten Eintrag bedienen kann. */
    fun heuristicPatterns(c: CandidateExercise): Set<MovementPattern> {
        val m = c.primary.firstOrNull() ?: return emptySet()
        val n = c.matchName.lowercase()
        // Ohne Mechanik-Angabe ist die Einordnung zu unsicher; nur eigene Übungen werden dann als Grundübung angenommen.
        if (c.mechanic == null && !c.isCustom) return emptySet()
        val compound = c.mechanic != Mechanic.ISOLATION
        return when (m) {
            Muscle.QUADS -> if (!compound) setOf(MovementPattern.QUAD_ISO)
                else if (listOf("lunge", "split", "step").any { it in n }) setOf(MovementPattern.SINGLE_LEG) else setOf(MovementPattern.SQUAT)
            Muscle.HAMSTRINGS -> if (compound) setOf(MovementPattern.HINGE) else setOf(MovementPattern.HAM_CURL)
            Muscle.GLUTES -> if (compound) setOf(MovementPattern.HINGE, MovementPattern.GLUTE) else setOf(MovementPattern.GLUTE)
            Muscle.LOWER_BACK -> if (compound) setOf(MovementPattern.HINGE) else emptySet()
            Muscle.CHEST -> when {
                !compound -> setOf(MovementPattern.CHEST_ISO)
                "incline" in n -> setOf(MovementPattern.INCLINE_PUSH)
                else -> setOf(MovementPattern.HORIZONTAL_PUSH)
            }
            Muscle.FRONT_DELTS -> if (compound && c.force != ForceType.PULL) setOf(MovementPattern.VERTICAL_PUSH) else emptySet()
            Muscle.SIDE_DELTS -> if (compound && c.force != ForceType.PULL) setOf(MovementPattern.VERTICAL_PUSH) else setOf(MovementPattern.SIDE_DELT)
            Muscle.REAR_DELTS -> setOf(MovementPattern.REAR_DELT)
            Muscle.LATS -> if (listOf("pulldown", "pull-up", "pullup", "chin").any { it in n }) setOf(MovementPattern.VERTICAL_PULL)
                else if (compound) setOf(MovementPattern.HORIZONTAL_PULL) else emptySet()
            Muscle.UPPER_BACK -> if (compound) setOf(MovementPattern.HORIZONTAL_PULL) else emptySet()
            Muscle.BICEPS -> if (compound) emptySet() else setOf(MovementPattern.BICEPS)
            Muscle.TRICEPS -> if (compound) emptySet() else setOf(MovementPattern.TRICEPS)
            Muscle.CALVES -> setOf(MovementPattern.CALVES)
            Muscle.ABS -> setOf(MovementPattern.ABS)
            Muscle.TRAPS -> setOf(MovementPattern.TRAPS)
            Muscle.ADDUCTORS -> setOf(MovementPattern.ADDUCTOR)
            Muscle.ABDUCTORS -> setOf(MovementPattern.GLUTE)
            Muscle.NECK, Muscle.FOREARMS -> emptySet()
        }
    }

    /** Isolations- bzw. Zusatzmuster, mit dem sich ein Fokusmuskel gezielt aufstocken lässt. */
    fun focusPattern(m: Muscle): MovementPattern? = when (m) {
        Muscle.CHEST -> MovementPattern.CHEST_ISO
        Muscle.LATS -> MovementPattern.VERTICAL_PULL
        Muscle.UPPER_BACK -> MovementPattern.HORIZONTAL_PULL
        Muscle.TRAPS, Muscle.NECK -> MovementPattern.TRAPS
        Muscle.LOWER_BACK -> MovementPattern.HINGE
        Muscle.FRONT_DELTS -> MovementPattern.VERTICAL_PUSH
        Muscle.SIDE_DELTS -> MovementPattern.SIDE_DELT
        Muscle.REAR_DELTS -> MovementPattern.REAR_DELT
        Muscle.BICEPS, Muscle.FOREARMS -> MovementPattern.BICEPS
        Muscle.TRICEPS -> MovementPattern.TRICEPS
        Muscle.ABS -> MovementPattern.ABS
        Muscle.QUADS -> MovementPattern.QUAD_ISO
        Muscle.HAMSTRINGS -> MovementPattern.HAM_CURL
        Muscle.GLUTES, Muscle.ABDUCTORS -> MovementPattern.GLUTE
        Muscle.ADDUCTORS -> MovementPattern.ADDUCTOR
        Muscle.CALVES -> MovementPattern.CALVES
    }
}
