package de.gymtracker.core.program

import de.gymtracker.core.i18n.tr
import de.gymtracker.core.model.ProgramGoal
import de.gymtracker.core.model.ProgressionRule

/** Für wen eine Vorlage gedacht ist. */
enum class TemplateLevel(val label: String) { BEGINNER(tr("Anfänger", "Beginner")), ADVANCED(tr("Fortgeschritten", "Advanced")) }

/**
 * Eine Übung der Vorlage. [externalId] verweist auf free-exercise-db (wie im Plan-Generator).
 * [sets] beschreibt jeden Arbeitssatz einzeln (Wdh.-Bereich, Ziel-RIR).
 */
data class TemplateExercise(
    val externalId: String,
    /** Anzeigename für Hinweise, falls die Übung fehlt. */
    val label: String,
    val sets: List<PlannedSetFile>,
    val rule: ProgressionRule = PlanDefaults.MANUAL.progression,
    val notes: String = "",
)

data class TemplateDay(val name: String, val exercises: List<TemplateExercise>)

data class TemplateWeek(val days: List<TemplateDay>, val isDeload: Boolean = false, val notes: String = "")

/**
 * Bekannte Programmstrukturen als eigene, frei formulierte Vorlagen. Es werden keine Texte oder Tabellen
 * aus Büchern oder Apps übernommen, nur die allgemein bekannten Aufbauprinzipien (Split, Wochenwelle).
 */
data class ProgramTemplate(
    val id: String,
    val name: String,
    val description: String,
    val level: TemplateLevel,
    val daysPerWeek: Int,
    val goal: ProgramGoal,
    val weeks: List<TemplateWeek>,
    /** Optionale Deload-Woche, die nur auf Wunsch angehängt wird (nur bei Kraftblöcken). */
    val optionalDeload: TemplateWeek? = null,
    val notes: List<String> = emptyList(),
) {
    /** Alle referenzierten Übungs-IDs (inklusive optionaler Deload-Woche). */
    val externalIds: Set<String>
        get() = (weeks + listOfNotNull(optionalDeload)).flatMap { w -> w.days.flatMap { d -> d.exercises.map { it.externalId } } }.toSet()

    /**
     * Baut das Austauschformat für den Import. [includeDeload] hängt die optionale Deload-Woche an.
     * Die Pause bleibt beim App-Standard (0 = Einstellung "Standardpause").
     */
    fun toProgramFile(includeDeload: Boolean = false): ProgramFile {
        val all = weeks + listOfNotNull(optionalDeload.takeIf { includeDeload })
        return ProgramFile(
            name = name,
            goal = goal.name,
            notes = (listOf(description) + notes).joinToString("\n") { "• $it" },
            weeks = all.map { w ->
                WeekFile(
                    isDeload = w.isDeload,
                    notes = w.notes,
                    days = w.days.map { d ->
                        DayFile(
                            name = d.name,
                            exercises = d.exercises.map { e ->
                                PlannedExerciseFile(
                                    exercise = ExerciseRef(e.externalId, e.label, "OTHER", emptyList(), emptyList()),
                                    progressionRule = e.rule.name,
                                    restSeconds = PlanDefaults.MANUAL.restSeconds,
                                    notes = e.notes,
                                    sets = e.sets,
                                )
                            },
                        )
                    },
                )
            },
        )
    }
}

object ProgramTemplates {

    private fun sets(n: Int, min: Int, max: Int, rir: Int) = List(n) { PlannedSetFile(repsMin = min, repsMax = max, targetRir = rir) }
    private fun ex(id: String, label: String, n: Int, min: Int, max: Int, rir: Int, notes: String = "") =
        TemplateExercise(id, label, sets(n, min, max, rir), notes = notes)

    // Anfänger: einfache, gut geführte Übungen (Maschinen, Kurzhanteln, Kabel), RIR 2, Doppelte Progression.
    private val fullBodyBeginner = ProgramTemplate(
        id = "fullbody_beginner_3",
        name = tr("Ganzkörper für Anfänger (3×/Woche)", "Full body for beginners (3×/week)"),
        description = tr("Drei Ganzkörper-Einheiten pro Woche mit einfachen, gut kontrollierbaren Übungen. Jede Muskelgruppe wird dreimal pro Woche mit wenigen Sätzen trainiert.", "Three full-body sessions per week with simple, easily controlled exercises. Each muscle group is trained three times a week with few sets."),
        level = TemplateLevel.BEGINNER,
        daysPerWeek = 3,
        goal = ProgramGoal.HYPERTROPHY,
        weeks = listOf(
            TemplateWeek(
                listOf(
                    TemplateDay(
                        tr("Ganzkörper A", "Full body A"),
                        listOf(
                            ex("Goblet_Squat", "Goblet Squat", 3, 8, 12, 2),
                            ex("Dumbbell_Bench_Press", tr("Kurzhantel-Bankdrücken", "Dumbbell bench press"), 3, 8, 12, 2),
                            ex("Seated_Cable_Rows", tr("Rudern am Kabel", "Cable row"), 3, 10, 12, 2),
                            ex("Lying_Leg_Curls", tr("Beinbeuger liegend", "Lying leg curl"), 2, 10, 15, 2),
                            ex("Side_Lateral_Raise", tr("Seitheben", "Lateral raise"), 2, 12, 15, 2),
                            ex("Crunches", "Crunches", 2, 12, 15, 2),
                        ),
                    ),
                    TemplateDay(
                        tr("Ganzkörper B", "Full body B"),
                        listOf(
                            ex("Leg_Press", tr("Beinpresse", "Leg press"), 3, 10, 12, 2),
                            ex("Wide-Grip_Lat_Pulldown", tr("Latziehen", "Lat pulldown"), 3, 8, 12, 2),
                            ex("Dumbbell_Shoulder_Press", tr("Schulterdrücken mit Kurzhanteln", "Dumbbell shoulder press"), 3, 8, 12, 2),
                            ex("Barbell_Hip_Thrust", "Hip Thrust", 2, 8, 12, 2),
                            ex("Barbell_Curl", tr("Bizepscurl", "Biceps curl"), 2, 10, 12, 2),
                            ex("Triceps_Pushdown", tr("Trizepsdrücken am Kabel", "Cable triceps pushdown"), 2, 10, 12, 2),
                        ),
                    ),
                    TemplateDay(
                        tr("Ganzkörper C", "Full body C"),
                        listOf(
                            ex("Dumbbell_Lunges", tr("Ausfallschritte mit Kurzhanteln", "Dumbbell lunges"), 2, 10, 12, 2),
                            ex("Machine_Bench_Press", tr("Brustpresse", "Chest press machine"), 3, 8, 12, 2),
                            ex("One-Arm_Dumbbell_Row", tr("Einarmiges Kurzhantelrudern", "One-arm dumbbell row"), 3, 8, 12, 2),
                            ex("Leg_Extensions", tr("Beinstrecker", "Leg extension"), 2, 12, 15, 2),
                            ex("Face_Pull", "Face Pulls", 2, 12, 15, 2),
                            ex("Seated_Calf_Raise", tr("Wadenheben sitzend", "Seated calf raise"), 2, 10, 15, 2),
                        ),
                    ),
                ),
            ),
        ),
        notes = listOf(
            tr("Zwischen zwei Einheiten mindestens einen Tag Pause, z. B. Mo/Mi/Fr.", "At least one day of rest between two sessions, e.g. Mon/Wed/Fri."),
            tr("Erst die Wiederholungen bis zum oberen Ende steigern, dann das Gewicht erhöhen. Technik vor Gewicht.", "First raise the reps to the top of the range, then increase the weight. Technique before weight."),
        ),
    )

    private val upperLower = ProgramTemplate(
        id = "upper_lower_4",
        name = tr("Oberkörper/Unterkörper (4×/Woche)", "Upper/Lower (4×/week)"),
        description = tr("Zwei Oberkörper- und zwei Unterkörper-Tage. Jeder Muskel wird zweimal pro Woche trainiert, Tag A schwerer mit Grundübungen, Tag B mit mehr Wiederholungen.", "Two upper-body and two lower-body days. Each muscle is trained twice a week, day A heavier with compound lifts, day B with more reps."),
        level = TemplateLevel.ADVANCED,
        daysPerWeek = 4,
        goal = ProgramGoal.HYPERTROPHY,
        weeks = listOf(
            TemplateWeek(
                listOf(
                    TemplateDay(
                        tr("Oberkörper A", "Upper A"),
                        listOf(
                            ex("Barbell_Bench_Press_-_Medium_Grip", tr("Bankdrücken", "Bench press"), 4, 5, 8, 2),
                            ex("Bent_Over_Barbell_Row", tr("Langhantelrudern", "Barbell row"), 4, 6, 10, 2),
                            ex("Standing_Military_Press", tr("Schulterdrücken stehend", "Standing overhead press"), 3, 6, 10, 2),
                            ex("Wide-Grip_Lat_Pulldown", tr("Latziehen", "Lat pulldown"), 3, 8, 12, 1),
                            ex("Side_Lateral_Raise", tr("Seitheben", "Lateral raise"), 3, 12, 15, 1),
                            ex("Barbell_Curl", tr("Bizepscurl", "Biceps curl"), 2, 8, 12, 1),
                            ex("Triceps_Pushdown", tr("Trizepsdrücken am Kabel", "Cable triceps pushdown"), 2, 10, 15, 1),
                        ),
                    ),
                    TemplateDay(
                        tr("Unterkörper A", "Lower A"),
                        listOf(
                            ex("Barbell_Squat", tr("Kniebeuge", "Squat"), 4, 5, 8, 2),
                            ex("Romanian_Deadlift", tr("Rumänisches Kreuzheben", "Romanian deadlift"), 3, 6, 10, 2),
                            ex("Leg_Press", tr("Beinpresse", "Leg press"), 3, 10, 12, 1),
                            ex("Lying_Leg_Curls", tr("Beinbeuger liegend", "Lying leg curl"), 3, 10, 15, 1),
                            ex("Seated_Calf_Raise", tr("Wadenheben sitzend", "Seated calf raise"), 3, 10, 15, 1),
                            ex("Hanging_Leg_Raise", tr("Beinheben hängend", "Hanging leg raise"), 2, 10, 15, 1),
                        ),
                    ),
                    TemplateDay(
                        tr("Oberkörper B", "Upper B"),
                        listOf(
                            ex("Incline_Dumbbell_Press", tr("Schrägbankdrücken mit Kurzhanteln", "Incline dumbbell press"), 4, 8, 12, 2),
                            ex("Pullups", tr("Klimmzüge", "Pull-ups"), 3, 6, 10, 2),
                            ex("Seated_Dumbbell_Press", tr("Schulterdrücken sitzend", "Seated shoulder press"), 3, 8, 12, 1),
                            ex("Seated_Cable_Rows", tr("Rudern am Kabel", "Cable row"), 3, 8, 12, 1),
                            ex("Cable_Crossover", tr("Kabel-Crossover", "Cable crossover"), 2, 12, 15, 1),
                            ex("Hammer_Curls", tr("Hammercurls", "Hammer curls"), 2, 10, 12, 1),
                            ex("Cable_Rope_Overhead_Triceps_Extension", tr("Trizepsstrecken über Kopf am Seil", "Overhead rope triceps extension"), 2, 10, 15, 1),
                        ),
                    ),
                    TemplateDay(
                        tr("Unterkörper B", "Lower B"),
                        listOf(
                            ex("Barbell_Deadlift", tr("Kreuzheben", "Deadlift"), 3, 4, 6, 2),
                            ex("Hack_Squat", tr("Hackenschmidt-Kniebeuge", "Hack squat"), 3, 8, 12, 1),
                            ex("Barbell_Hip_Thrust", "Hip Thrust", 3, 8, 12, 1),
                            ex("Seated_Leg_Curl", tr("Beinbeuger sitzend", "Seated leg curl"), 3, 10, 15, 1),
                            ex("Leg_Extensions", tr("Beinstrecker", "Leg extension"), 2, 12, 15, 1),
                            ex("Seated_Calf_Raise", tr("Wadenheben sitzend", "Seated calf raise"), 3, 12, 15, 1),
                        ),
                    ),
                ),
            ),
        ),
        notes = listOf(tr("Reihenfolge z. B. Mo Oberkörper A, Di Unterkörper A, Do Oberkörper B, Fr Unterkörper B.", "Order e.g. Mon upper A, Tue lower A, Thu upper B, Fri lower B.")),
    )

    private val pushPullLegs = ProgramTemplate(
        id = "ppl_6",
        name = tr("Push/Pull/Beine (6×/Woche)", "Push/Pull/Legs (6×/week)"),
        description = tr("Drücken, Ziehen und Beine im Wechsel, jeder Tag zweimal pro Woche mit unterschiedlichen Schwerpunkten. Hohes Wochenvolumen, für Erfahrene mit genug Zeit zur Erholung.", "Pushing, pulling and legs in rotation, each day twice a week with different emphases. High weekly volume, for experienced lifters with enough time to recover."),
        level = TemplateLevel.ADVANCED,
        daysPerWeek = 6,
        goal = ProgramGoal.HYPERTROPHY,
        weeks = listOf(
            TemplateWeek(
                listOf(
                    TemplateDay(
                        "Push A",
                        listOf(
                            ex("Barbell_Bench_Press_-_Medium_Grip", tr("Bankdrücken", "Bench press"), 4, 5, 8, 2),
                            ex("Standing_Military_Press", tr("Schulterdrücken stehend", "Standing overhead press"), 3, 6, 10, 2),
                            ex("Incline_Dumbbell_Press", tr("Schrägbankdrücken mit Kurzhanteln", "Incline dumbbell press"), 3, 8, 12, 1),
                            ex("Side_Lateral_Raise", tr("Seitheben", "Lateral raise"), 3, 12, 15, 1),
                            ex("Triceps_Pushdown", tr("Trizepsdrücken am Kabel", "Cable triceps pushdown"), 3, 10, 15, 1),
                        ),
                    ),
                    TemplateDay(
                        "Pull A",
                        listOf(
                            ex("Bent_Over_Barbell_Row", tr("Langhantelrudern", "Barbell row"), 4, 6, 10, 2),
                            ex("Pullups", tr("Klimmzüge", "Pull-ups"), 3, 6, 10, 2),
                            ex("Face_Pull", "Face Pulls", 3, 12, 15, 1),
                            ex("Barbell_Curl", tr("Bizepscurl", "Biceps curl"), 3, 8, 12, 1),
                            ex("Hammer_Curls", tr("Hammercurls", "Hammer curls"), 2, 10, 12, 1),
                        ),
                    ),
                    TemplateDay(
                        tr("Beine A", "Legs A"),
                        listOf(
                            ex("Barbell_Squat", tr("Kniebeuge", "Squat"), 4, 5, 8, 2),
                            ex("Romanian_Deadlift", tr("Rumänisches Kreuzheben", "Romanian deadlift"), 3, 8, 10, 2),
                            ex("Leg_Press", tr("Beinpresse", "Leg press"), 3, 10, 12, 1),
                            ex("Lying_Leg_Curls", tr("Beinbeuger liegend", "Lying leg curl"), 3, 10, 15, 1),
                            ex("Seated_Calf_Raise", tr("Wadenheben sitzend", "Seated calf raise"), 4, 10, 15, 1),
                        ),
                    ),
                    TemplateDay(
                        "Push B",
                        listOf(
                            ex("Barbell_Incline_Bench_Press_-_Medium_Grip", tr("Schrägbankdrücken mit Langhantel", "Incline barbell bench press"), 4, 6, 10, 2),
                            ex("Dumbbell_Shoulder_Press", tr("Schulterdrücken mit Kurzhanteln", "Dumbbell shoulder press"), 3, 8, 12, 1),
                            ex("Dips_-_Triceps_Version", "Dips", 3, 8, 12, 1),
                            ex("Cable_Crossover", tr("Kabel-Crossover", "Cable crossover"), 3, 12, 15, 1),
                            ex("Side_Lateral_Raise", tr("Seitheben", "Lateral raise"), 3, 12, 15, 1),
                            ex("Cable_Rope_Overhead_Triceps_Extension", tr("Trizepsstrecken über Kopf am Seil", "Overhead rope triceps extension"), 2, 10, 15, 1),
                        ),
                    ),
                    TemplateDay(
                        "Pull B",
                        listOf(
                            ex("Barbell_Deadlift", tr("Kreuzheben", "Deadlift"), 3, 3, 5, 2),
                            ex("Wide-Grip_Lat_Pulldown", tr("Latziehen", "Lat pulldown"), 3, 8, 12, 1),
                            ex("Seated_Cable_Rows", tr("Rudern am Kabel", "Cable row"), 3, 8, 12, 1),
                            ex("Reverse_Flyes", "Reverse Flys", 3, 12, 15, 1),
                            ex("Hammer_Curls", tr("Hammercurls", "Hammer curls"), 3, 10, 12, 1),
                        ),
                    ),
                    TemplateDay(
                        tr("Beine B", "Legs B"),
                        listOf(
                            ex("Hack_Squat", tr("Hackenschmidt-Kniebeuge", "Hack squat"), 4, 8, 12, 1),
                            ex("Barbell_Hip_Thrust", "Hip Thrust", 3, 8, 12, 1),
                            ex("Split_Squat_with_Dumbbells", tr("Split Squats mit Kurzhanteln", "Dumbbell split squats"), 3, 8, 12, 1),
                            ex("Seated_Leg_Curl", tr("Beinbeuger sitzend", "Seated leg curl"), 3, 10, 15, 1),
                            ex("Leg_Extensions", tr("Beinstrecker", "Leg extension"), 3, 12, 15, 1),
                            ex("Seated_Calf_Raise", tr("Wadenheben sitzend", "Seated calf raise"), 3, 12, 15, 1),
                        ),
                    ),
                ),
            ),
        ),
        notes = listOf(tr("Ein Ruhetag pro Woche, z. B. nach Beine B. Bei schlechter Erholung lieber Sätze streichen als Einheiten.", "One rest day per week, e.g. after legs B. If recovery is poor, cut sets rather than sessions.")),
    )

    // Kraftblock: Wochenwelle 5er → 3er → 5/3/1 für die vier Grundübungen, Gewicht aus einem Trainingsmaximum.
    private fun mainLift(id: String, label: String, week: Int, deload: Boolean = false): TemplateExercise {
        val (reps, pct) = when {
            deload -> listOf(5, 5, 5) to "40 / 50 / 60 %"
            week == 0 -> listOf(5, 5, 5) to "65 / 75 / 85 %"
            week == 1 -> listOf(3, 3, 3) to "70 / 80 / 90 %"
            else -> listOf(5, 3, 1) to "75 / 85 / 95 %"
        }
        val sets = reps.mapIndexed { i, r ->
            val last = i == reps.lastIndex && !deload
            // Letzter Satz: mindestens die Vorgabe, dann so viele saubere Wiederholungen wie möglich (1 in Reserve).
            PlannedSetFile(repsMin = r, repsMax = if (last) r + 5 else r, targetRir = if (deload) 4 else if (last) 1 else 2)
        }
        val note = if (deload) {
            tr("Deload: leichte Sätze mit $pct des Trainingsmaximums.", "Deload: light sets with $pct of the training max.")
        } else {
            tr("Gewichte: $pct des Trainingsmaximums. Letzter Satz: so viele saubere Wiederholungen wie möglich, eine in Reserve.", "Weights: $pct of the training max. Last set: as many clean reps as possible, one in reserve.")
        }
        return TemplateExercise(id, label, sets, ProgressionRule.NONE, note)
    }

    private fun strengthDays(week: Int, deload: Boolean = false): List<TemplateDay> {
        val acc = if (deload) 2 else 3
        return listOf(
            TemplateDay(
                tr("Kniebeuge-Tag", "Squat day"),
                listOf(
                    mainLift("Barbell_Squat", tr("Kniebeuge", "Squat"), week, deload),
                    ex("Leg_Press", tr("Beinpresse", "Leg press"), acc, 8, 12, 2),
                    ex("Lying_Leg_Curls", tr("Beinbeuger liegend", "Lying leg curl"), acc, 10, 15, 2),
                    ex("Hanging_Leg_Raise", tr("Beinheben hängend", "Hanging leg raise"), acc, 10, 15, 2),
                ),
            ),
            TemplateDay(
                tr("Bankdrück-Tag", "Bench press day"),
                listOf(
                    mainLift("Barbell_Bench_Press_-_Medium_Grip", tr("Bankdrücken", "Bench press"), week, deload),
                    ex("Dumbbell_Bench_Press", tr("Kurzhantel-Bankdrücken", "Dumbbell bench press"), acc, 8, 12, 2),
                    ex("One-Arm_Dumbbell_Row", tr("Einarmiges Kurzhantelrudern", "One-arm dumbbell row"), acc, 8, 12, 2),
                    ex("Triceps_Pushdown", tr("Trizepsdrücken am Kabel", "Cable triceps pushdown"), acc, 10, 15, 2),
                ),
            ),
            TemplateDay(
                tr("Kreuzheben-Tag", "Deadlift day"),
                listOf(
                    mainLift("Barbell_Deadlift", tr("Kreuzheben", "Deadlift"), week, deload),
                    ex("Romanian_Deadlift", tr("Rumänisches Kreuzheben", "Romanian deadlift"), acc, 8, 10, 2),
                    ex("Dumbbell_Lunges", tr("Ausfallschritte mit Kurzhanteln", "Dumbbell lunges"), acc, 8, 12, 2),
                    ex("Crunches", "Crunches", acc, 12, 15, 2),
                ),
            ),
            TemplateDay(
                tr("Schulterdrück-Tag", "Overhead press day"),
                listOf(
                    mainLift("Standing_Military_Press", tr("Schulterdrücken stehend", "Standing overhead press"), week, deload),
                    ex("Pullups", tr("Klimmzüge", "Pull-ups"), acc, 6, 10, 2),
                    ex("Side_Lateral_Raise", tr("Seitheben", "Lateral raise"), acc, 12, 15, 2),
                    ex("Barbell_Curl", tr("Bizepscurl", "Biceps curl"), acc, 8, 12, 2),
                ),
            ),
        )
    }

    private val strengthBlock = ProgramTemplate(
        id = "strength_531_4",
        name = tr("Kraftblock 5/3/1-Stil (4×/Woche)", "Strength block 5/3/1 style (4×/week)"),
        description = tr("Ein Tag pro Grundübung (Kniebeuge, Bankdrücken, Kreuzheben, Schulterdrücken). Die Hauptübung folgt einer Drei-Wochen-Welle: 3×5, 3×3, dann 5/3/1, danach Zusatzübungen.", "One day per main lift (squat, bench press, deadlift, overhead press). The main lift follows a three-week wave: 3×5, 3×3, then 5/3/1, followed by accessory exercises."),
        level = TemplateLevel.ADVANCED,
        daysPerWeek = 4,
        goal = ProgramGoal.STRENGTH,
        weeks = listOf(
            TemplateWeek(strengthDays(0), notes = tr("Woche 1: drei Sätze à 5", "Week 1: three sets of 5")),
            TemplateWeek(strengthDays(1), notes = tr("Woche 2: drei Sätze à 3", "Week 2: three sets of 3")),
            TemplateWeek(strengthDays(2), notes = tr("Woche 3: 5, 3, 1", "Week 3: 5, 3, 1")),
        ),
        optionalDeload = TemplateWeek(strengthDays(3, deload = true), isDeload = true, notes = tr("Woche 4: Deload, leicht", "Week 4: deload, light")),
        notes = listOf(
            tr("Trainingsmaximum: etwa 90 % deines aktuellen 1RM (oder eines geschätzten 1RM aus einem sauberen 3–5er-Satz). Die Prozente in den Übungsnotizen beziehen sich darauf.", "Training max: about 90 % of your current 1RM (or an estimated 1RM from a clean set of 3–5). The percentages in the exercise notes refer to it."),
            tr("Nach jedem Block das Trainingsmaximum erhöhen: Oberkörper +2,5 kg, Unterkörper +5 kg. Schaffst du im letzten Satz die Vorgabe nicht, bleibt es gleich.", "Raise the training max after each block: upper body +2.5 kg, lower body +5 kg. If you miss the target in the last set, it stays the same."),
            tr("Zusatzübungen nutzen die Doppelte Progression.", "Accessory exercises use double progression."),
        ),
    )

    /** Reihenfolge der Auswahl: erst Level, dann Trainingstage. */
    val SORTED: List<ProgramTemplate> by lazy { ALL.sortedWith(compareBy({ it.level }, { it.daysPerWeek })) }

    val ALL: List<ProgramTemplate> = listOf(fullBodyBeginner, upperLower, pushPullLegs, strengthBlock)

    fun byId(id: String): ProgramTemplate? = ALL.firstOrNull { it.id == id }
}
