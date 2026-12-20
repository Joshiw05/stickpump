package de.gymtracker.core.machines

import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.ExerciseCategory
import de.gymtracker.core.model.Muscle

/**
 * Ordnet JEDER Übung eine eigene 2D-Animation zu: Geräte aus dem Katalog über ihr Bewegungsmuster,
 * alle anderen über Name, Equipment, Kategorie und Hauptmuskel. Es gibt immer ein Ergebnis.
 */
object MotionResolver {

    fun resolve(
        name: String,
        equipment: Equipment,
        category: ExerciseCategory = ExerciseCategory.STRENGTH,
        primary: List<Muscle> = emptyList(),
        machinePattern: String? = null,
    ): MotionSpec {
        machinePattern?.let { MotionLibrary.forPattern(it) }?.let { return it }
        val id = patternFor(name, equipment, category, primary)
        val base = MotionLibrary.forPattern(id) ?: MotionLibrary.all.getValue("squat")
        return withProp(base, equipment)
    }

    /** Gewicht/Griff passend zum Equipment; Maschinenmuster behalten ihr eigenes Gerät. */
    fun withProp(spec: MotionSpec, equipment: Equipment): MotionSpec {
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
        return spec.copy(prop = if (noProp) Prop.NONE else prop)
    }

    private val NO_PROP = setOf("run", "bike", "row_erg", "pushup", "plank", "pullup", "dip_bars", "bench_dip", "stretch", "leg_raise", "floor_crunch")

    /** Muster, die ihr Gerät selbst zeichnen (aus dem Gerätekatalog). */
    private val MACHINE_DRAWN: Set<String> by lazy { MotionLibrary.all.keys - FreeMotions.build().map { it.id }.toSet() }

    private fun has(n: String, vararg keys: String) = keys.any { it in n }

    fun patternFor(name: String, equipment: Equipment, category: ExerciseCategory, primary: List<Muscle>): String {
        val n = name.lowercase()
        val machine = equipment == Equipment.MACHINE
        val cable = equipment == Equipment.CABLE
        when (category) {
            ExerciseCategory.CARDIO -> return when {
                has(n, "bike", "bicycl", "cycl", "spinning") -> "bike"
                has(n, "row") -> "row_erg"
                else -> "run"
            }
            ExerciseCategory.STRETCHING -> return "stretch"
            else -> Unit
        }
        return when {
            has(n, "farmer", "carry", "yoke", "walk", "sled", "suitcase") -> "carry"
            has(n, "leg press") -> "leg_press"
            has(n, "hack squat") -> "hack"
            has(n, "front squat", "goblet", "zercher") -> "front_squat"
            has(n, "lunge", "split squat", "step-up", "step up", "stepup", "bulgarian") -> "lunge"
            has(n, "squat") -> if (machine) "squat_machine" else "squat"
            has(n, "romanian", "stiff-leg", "stiff leg", "rdl", "good morning", "good-morning") -> "rdl"
            has(n, "swing") -> "kb_swing"
            has(n, "deadlift", "rack pull", "clean", "snatch", "power pull") || (has(n, "high pull") && !has(n, "pulley")) -> "deadlift"
            has(n, "hip thrust", "glute bridge", "butt lift", "hip lift", "hip raise", "bridge") && !has(n, "ab ") -> "hip_thrust"
            has(n, "calf", "calves", "heel raise", "toe raise") -> if (has(n, "seated")) "calf_seated" else "calf_standing"
            has(n, "leg extension") -> "leg_ext"
            has(n, "leg curl", "hamstring curl") -> when {
                has(n, "seated") -> "leg_curl_seated"
                has(n, "standing") -> "leg_curl_standing"
                else -> "leg_curl_lying"
            }
            has(n, "glute ham", "reverse hyper") -> "glute_ham"
            has(n, "abduct") -> "abductor"
            has(n, "adduct") -> "adductor"
            has(n, "kickback", "kick back", "donkey kick", "glute kick") ->
                if (Muscle.TRICEPS in primary || has(n, "tricep")) "kickback" else "glute_kick"
            has(n, "front") && has(n, "raise") -> "front_raise"
            has(n, "push-up", "pushup", "push up", "press-up") -> "pushup"
            has(n, "plank", "bridge") -> "plank"
            has(n, "bench dip", "dips - bench", "bank-dip", "bankdip") -> "bench_dip"
            has(n, "dip") -> if (machine) "dip" else "dip_bars"
            has(n, "pullover") -> "pullover"
            has(n, "pull-up", "pullup", "pull up", "chin-up", "chinup", "chin up", "muscle up") -> if (machine) "assist_dip_chin" else "pullup"
            has(n, "pulldown", "pull-down", "pull down") -> "pulldown"
            has(n, "face pull") -> "face_pull"
            has(n, "upright row") -> "upright_row"
            has(n, "t-bar", "t bar") -> "tbar"
            has(n, "row") -> when {
                has(n, "seated", "cable", "low pulley", "machine", "elevated") || cable || machine -> "row_seated"
                has(n, "high") -> "high_row"
                else -> "bent_row"
            }
            has(n, "shrug") -> "shrug"
            has(n, "rear delt", "reverse fly", "reverse flye", "reverse machine fly", "rear lateral", "back fly", "back flye") -> "rear_delt"
            has(n, "crossover", "cross over", "iron cross") -> "cable_cross"
            has(n, "pec deck", "with pads", "polster") -> "fly"
            has(n, "butterfly") && equipment == Equipment.MACHINE -> "fly_straight"
            has(n, "fly", "flye", "butterfly") -> "fly"
            has(n, "lateral raise", "side lateral", "deltoid raise", "side raise", "lateral") -> if (machine) "lateral_raise" else "lateral_raise_standing"
            has(n, "front raise", "front cable raise", "front plate raise", "front two-dumbbell") -> "front_raise"
            has(n, "pushdown", "push-down", "pressdown") -> "pushdown"
            has(n, "skull", "french", "overhead tricep", "overhead extension", "triceps extension", "tricep extension", "lying tricep") ->
                if (machine) "triceps" else "triceps_overhead"
            has(n, "curl") && has(n, "lying") && cable -> if (has(n, "high pulley")) "cable_curl_lying_high" else "cable_curl_lying"
            has(n, "curl") -> if (machine || has(n, "preacher")) "biceps" else "curl"
            has(n, "incline") && has(n, "press", "bench") -> if (machine) "incline_press" else "incline_bench"
            has(n, "decline") && has(n, "press", "bench") -> if (machine) "decline_press" else "bench"
            has(n, "bench press", "floor press", "board press", "chest press", "pin press", "close-grip press", "close grip press") ->
                if (machine) "chest_press" else "bench"
            has(n, "shoulder press", "military", "overhead press", "arnold", "push press", "jerk", "press behind", "seated press", "standing press", "bradford") ->
                if (machine) "shoulder_press" else "overhead_press"
            has(n, "crunch", "sit-up", "situp", "sit up", "jackknife", "v-up", "toe touch", "roll-out", "rollout", "ab wheel") ->
                if (machine || cable) "crunch" else "floor_crunch"
            has(n, "leg raise", "knee raise", "knee tuck", "flutter", "scissor", "leg lift", "hanging") -> "leg_raise"
            has(n, "twist", "wood chop", "woodchop", "rotation", "oblique", "side bend", "pallof", "windmill", "russian") -> "rotary"
            has(n, "hyperextension", "back extension", "superman", "back raise") -> "low_back"
            has(n, "neck") -> "neck"
            has(n, "extension") && Muscle.QUADS in primary -> "leg_ext"
            has(n, "press") && Muscle.CHEST in primary -> if (machine) "chest_press" else "bench"
            has(n, "press") && primary.any { it.region == de.gymtracker.core.model.BodyRegion.SHOULDERS } -> if (machine) "shoulder_press" else "overhead_press"
            else -> byMuscle(primary.firstOrNull(), machine)
        }
    }

    private fun byMuscle(m: Muscle?, machine: Boolean): String = when (m) {
        Muscle.CHEST -> if (machine) "chest_press" else "bench"
        Muscle.LATS -> "pulldown"
        Muscle.UPPER_BACK -> if (machine) "row_seated" else "bent_row"
        Muscle.TRAPS -> "shrug"
        Muscle.LOWER_BACK -> "low_back"
        Muscle.FRONT_DELTS -> "overhead_press"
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
