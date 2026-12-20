package de.gymtracker.core.program

import de.gymtracker.core.model.ProgramGoal
import de.gymtracker.core.model.ProgressionRule

/** Für wen eine Vorlage gedacht ist. */
enum class TemplateLevel(val label: String) { BEGINNER("Anfänger"), ADVANCED("Fortgeschritten") }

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
        name = "Ganzkörper für Anfänger (3×/Woche)",
        description = "Drei Ganzkörper-Einheiten pro Woche mit einfachen, gut kontrollierbaren Übungen. Jede Muskelgruppe wird dreimal pro Woche mit wenigen Sätzen trainiert.",
        level = TemplateLevel.BEGINNER,
        daysPerWeek = 3,
        goal = ProgramGoal.HYPERTROPHY,
        weeks = listOf(
            TemplateWeek(
                listOf(
                    TemplateDay(
                        "Ganzkörper A",
                        listOf(
                            ex("Goblet_Squat", "Goblet Squat", 3, 8, 12, 2),
                            ex("Dumbbell_Bench_Press", "Kurzhantel-Bankdrücken", 3, 8, 12, 2),
                            ex("Seated_Cable_Rows", "Rudern am Kabel", 3, 10, 12, 2),
                            ex("Lying_Leg_Curls", "Beinbeuger liegend", 2, 10, 15, 2),
                            ex("Side_Lateral_Raise", "Seitheben", 2, 12, 15, 2),
                            ex("Crunches", "Crunches", 2, 12, 15, 2),
                        ),
                    ),
                    TemplateDay(
                        "Ganzkörper B",
                        listOf(
                            ex("Leg_Press", "Beinpresse", 3, 10, 12, 2),
                            ex("Wide-Grip_Lat_Pulldown", "Latziehen", 3, 8, 12, 2),
                            ex("Dumbbell_Shoulder_Press", "Schulterdrücken mit Kurzhanteln", 3, 8, 12, 2),
                            ex("Barbell_Hip_Thrust", "Hip Thrust", 2, 8, 12, 2),
                            ex("Barbell_Curl", "Bizepscurl", 2, 10, 12, 2),
                            ex("Triceps_Pushdown", "Trizepsdrücken am Kabel", 2, 10, 12, 2),
                        ),
                    ),
                    TemplateDay(
                        "Ganzkörper C",
                        listOf(
                            ex("Dumbbell_Lunges", "Ausfallschritte mit Kurzhanteln", 2, 10, 12, 2),
                            ex("Machine_Bench_Press", "Brustpresse", 3, 8, 12, 2),
                            ex("One-Arm_Dumbbell_Row", "Einarmiges Kurzhantelrudern", 3, 8, 12, 2),
                            ex("Leg_Extensions", "Beinstrecker", 2, 12, 15, 2),
                            ex("Face_Pull", "Face Pulls", 2, 12, 15, 2),
                            ex("Standing_Calf_Raises", "Wadenheben stehend", 2, 10, 15, 2),
                        ),
                    ),
                ),
            ),
        ),
        notes = listOf(
            "Zwischen zwei Einheiten mindestens einen Tag Pause, z. B. Mo/Mi/Fr.",
            "Erst die Wiederholungen bis zum oberen Ende steigern, dann das Gewicht erhöhen. Technik vor Gewicht.",
        ),
    )

    private val upperLower = ProgramTemplate(
        id = "upper_lower_4",
        name = "Oberkörper/Unterkörper (4×/Woche)",
        description = "Zwei Oberkörper- und zwei Unterkörper-Tage. Jeder Muskel wird zweimal pro Woche trainiert, Tag A schwerer mit Grundübungen, Tag B mit mehr Wiederholungen.",
        level = TemplateLevel.ADVANCED,
        daysPerWeek = 4,
        goal = ProgramGoal.HYPERTROPHY,
        weeks = listOf(
            TemplateWeek(
                listOf(
                    TemplateDay(
                        "Oberkörper A",
                        listOf(
                            ex("Barbell_Bench_Press_-_Medium_Grip", "Bankdrücken", 4, 5, 8, 2),
                            ex("Bent_Over_Barbell_Row", "Langhantelrudern", 4, 6, 10, 2),
                            ex("Standing_Military_Press", "Schulterdrücken stehend", 3, 6, 10, 2),
                            ex("Wide-Grip_Lat_Pulldown", "Latziehen", 3, 8, 12, 1),
                            ex("Side_Lateral_Raise", "Seitheben", 3, 12, 15, 1),
                            ex("Barbell_Curl", "Bizepscurl", 2, 8, 12, 1),
                            ex("Triceps_Pushdown", "Trizepsdrücken am Kabel", 2, 10, 15, 1),
                        ),
                    ),
                    TemplateDay(
                        "Unterkörper A",
                        listOf(
                            ex("Barbell_Squat", "Kniebeuge", 4, 5, 8, 2),
                            ex("Romanian_Deadlift", "Rumänisches Kreuzheben", 3, 6, 10, 2),
                            ex("Leg_Press", "Beinpresse", 3, 10, 12, 1),
                            ex("Lying_Leg_Curls", "Beinbeuger liegend", 3, 10, 15, 1),
                            ex("Standing_Calf_Raises", "Wadenheben stehend", 3, 10, 15, 1),
                            ex("Hanging_Leg_Raise", "Beinheben hängend", 2, 10, 15, 1),
                        ),
                    ),
                    TemplateDay(
                        "Oberkörper B",
                        listOf(
                            ex("Incline_Dumbbell_Press", "Schrägbankdrücken mit Kurzhanteln", 4, 8, 12, 2),
                            ex("Pullups", "Klimmzüge", 3, 6, 10, 2),
                            ex("Seated_Dumbbell_Press", "Schulterdrücken sitzend", 3, 8, 12, 1),
                            ex("Seated_Cable_Rows", "Rudern am Kabel", 3, 8, 12, 1),
                            ex("Cable_Crossover", "Kabel-Crossover", 2, 12, 15, 1),
                            ex("Hammer_Curls", "Hammercurls", 2, 10, 12, 1),
                            ex("Cable_Rope_Overhead_Triceps_Extension", "Trizepsstrecken über Kopf am Seil", 2, 10, 15, 1),
                        ),
                    ),
                    TemplateDay(
                        "Unterkörper B",
                        listOf(
                            ex("Barbell_Deadlift", "Kreuzheben", 3, 4, 6, 2),
                            ex("Hack_Squat", "Hackenschmidt-Kniebeuge", 3, 8, 12, 1),
                            ex("Barbell_Hip_Thrust", "Hip Thrust", 3, 8, 12, 1),
                            ex("Seated_Leg_Curl", "Beinbeuger sitzend", 3, 10, 15, 1),
                            ex("Leg_Extensions", "Beinstrecker", 2, 12, 15, 1),
                            ex("Seated_Calf_Raise", "Wadenheben sitzend", 3, 12, 15, 1),
                        ),
                    ),
                ),
            ),
        ),
        notes = listOf("Reihenfolge z. B. Mo Oberkörper A, Di Unterkörper A, Do Oberkörper B, Fr Unterkörper B."),
    )

    private val pushPullLegs = ProgramTemplate(
        id = "ppl_6",
        name = "Push/Pull/Beine (6×/Woche)",
        description = "Drücken, Ziehen und Beine im Wechsel, jeder Tag zweimal pro Woche mit unterschiedlichen Schwerpunkten. Hohes Wochenvolumen, für Erfahrene mit genug Zeit zur Erholung.",
        level = TemplateLevel.ADVANCED,
        daysPerWeek = 6,
        goal = ProgramGoal.HYPERTROPHY,
        weeks = listOf(
            TemplateWeek(
                listOf(
                    TemplateDay(
                        "Push A",
                        listOf(
                            ex("Barbell_Bench_Press_-_Medium_Grip", "Bankdrücken", 4, 5, 8, 2),
                            ex("Standing_Military_Press", "Schulterdrücken stehend", 3, 6, 10, 2),
                            ex("Incline_Dumbbell_Press", "Schrägbankdrücken mit Kurzhanteln", 3, 8, 12, 1),
                            ex("Side_Lateral_Raise", "Seitheben", 3, 12, 15, 1),
                            ex("Triceps_Pushdown", "Trizepsdrücken am Kabel", 3, 10, 15, 1),
                        ),
                    ),
                    TemplateDay(
                        "Pull A",
                        listOf(
                            ex("Bent_Over_Barbell_Row", "Langhantelrudern", 4, 6, 10, 2),
                            ex("Pullups", "Klimmzüge", 3, 6, 10, 2),
                            ex("Face_Pull", "Face Pulls", 3, 12, 15, 1),
                            ex("Barbell_Curl", "Bizepscurl", 3, 8, 12, 1),
                            ex("Hammer_Curls", "Hammercurls", 2, 10, 12, 1),
                        ),
                    ),
                    TemplateDay(
                        "Beine A",
                        listOf(
                            ex("Barbell_Squat", "Kniebeuge", 4, 5, 8, 2),
                            ex("Romanian_Deadlift", "Rumänisches Kreuzheben", 3, 8, 10, 2),
                            ex("Leg_Press", "Beinpresse", 3, 10, 12, 1),
                            ex("Lying_Leg_Curls", "Beinbeuger liegend", 3, 10, 15, 1),
                            ex("Standing_Calf_Raises", "Wadenheben stehend", 4, 10, 15, 1),
                        ),
                    ),
                    TemplateDay(
                        "Push B",
                        listOf(
                            ex("Barbell_Incline_Bench_Press_-_Medium_Grip", "Schrägbankdrücken mit Langhantel", 4, 6, 10, 2),
                            ex("Dumbbell_Shoulder_Press", "Schulterdrücken mit Kurzhanteln", 3, 8, 12, 1),
                            ex("Dips_-_Triceps_Version", "Dips", 3, 8, 12, 1),
                            ex("Cable_Crossover", "Kabel-Crossover", 3, 12, 15, 1),
                            ex("Side_Lateral_Raise", "Seitheben", 3, 12, 15, 1),
                            ex("Cable_Rope_Overhead_Triceps_Extension", "Trizepsstrecken über Kopf am Seil", 2, 10, 15, 1),
                        ),
                    ),
                    TemplateDay(
                        "Pull B",
                        listOf(
                            ex("Barbell_Deadlift", "Kreuzheben", 3, 3, 5, 2),
                            ex("Wide-Grip_Lat_Pulldown", "Latziehen", 3, 8, 12, 1),
                            ex("Seated_Cable_Rows", "Rudern am Kabel", 3, 8, 12, 1),
                            ex("Reverse_Flyes", "Reverse Flys", 3, 12, 15, 1),
                            ex("Hammer_Curls", "Hammercurls", 3, 10, 12, 1),
                        ),
                    ),
                    TemplateDay(
                        "Beine B",
                        listOf(
                            ex("Hack_Squat", "Hackenschmidt-Kniebeuge", 4, 8, 12, 1),
                            ex("Barbell_Hip_Thrust", "Hip Thrust", 3, 8, 12, 1),
                            ex("Split_Squat_with_Dumbbells", "Split Squats mit Kurzhanteln", 3, 8, 12, 1),
                            ex("Seated_Leg_Curl", "Beinbeuger sitzend", 3, 10, 15, 1),
                            ex("Leg_Extensions", "Beinstrecker", 3, 12, 15, 1),
                            ex("Seated_Calf_Raise", "Wadenheben sitzend", 3, 12, 15, 1),
                        ),
                    ),
                ),
            ),
        ),
        notes = listOf("Ein Ruhetag pro Woche, z. B. nach Beine B. Bei schlechter Erholung lieber Sätze streichen als Einheiten."),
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
            "Deload: leichte Sätze mit $pct des Trainingsmaximums."
        } else {
            "Gewichte: $pct des Trainingsmaximums. Letzter Satz: so viele saubere Wiederholungen wie möglich, eine in Reserve."
        }
        return TemplateExercise(id, label, sets, ProgressionRule.NONE, note)
    }

    private fun strengthDays(week: Int, deload: Boolean = false): List<TemplateDay> {
        val acc = if (deload) 2 else 3
        return listOf(
            TemplateDay(
                "Kniebeuge-Tag",
                listOf(
                    mainLift("Barbell_Squat", "Kniebeuge", week, deload),
                    ex("Leg_Press", "Beinpresse", acc, 8, 12, 2),
                    ex("Lying_Leg_Curls", "Beinbeuger liegend", acc, 10, 15, 2),
                    ex("Hanging_Leg_Raise", "Beinheben hängend", acc, 10, 15, 2),
                ),
            ),
            TemplateDay(
                "Bankdrück-Tag",
                listOf(
                    mainLift("Barbell_Bench_Press_-_Medium_Grip", "Bankdrücken", week, deload),
                    ex("Dumbbell_Bench_Press", "Kurzhantel-Bankdrücken", acc, 8, 12, 2),
                    ex("One-Arm_Dumbbell_Row", "Einarmiges Kurzhantelrudern", acc, 8, 12, 2),
                    ex("Triceps_Pushdown", "Trizepsdrücken am Kabel", acc, 10, 15, 2),
                ),
            ),
            TemplateDay(
                "Kreuzheben-Tag",
                listOf(
                    mainLift("Barbell_Deadlift", "Kreuzheben", week, deload),
                    ex("Romanian_Deadlift", "Rumänisches Kreuzheben", acc, 8, 10, 2),
                    ex("Dumbbell_Lunges", "Ausfallschritte mit Kurzhanteln", acc, 8, 12, 2),
                    ex("Crunches", "Crunches", acc, 12, 15, 2),
                ),
            ),
            TemplateDay(
                "Schulterdrück-Tag",
                listOf(
                    mainLift("Standing_Military_Press", "Schulterdrücken stehend", week, deload),
                    ex("Pullups", "Klimmzüge", acc, 6, 10, 2),
                    ex("Side_Lateral_Raise", "Seitheben", acc, 12, 15, 2),
                    ex("Barbell_Curl", "Bizepscurl", acc, 8, 12, 2),
                ),
            ),
        )
    }

    private val strengthBlock = ProgramTemplate(
        id = "strength_531_4",
        name = "Kraftblock 5/3/1-Stil (4×/Woche)",
        description = "Ein Tag pro Grundübung (Kniebeuge, Bankdrücken, Kreuzheben, Schulterdrücken). Die Hauptübung folgt einer Drei-Wochen-Welle: 3×5, 3×3, dann 5/3/1, danach Zusatzübungen.",
        level = TemplateLevel.ADVANCED,
        daysPerWeek = 4,
        goal = ProgramGoal.STRENGTH,
        weeks = listOf(
            TemplateWeek(strengthDays(0), notes = "Woche 1: drei Sätze à 5"),
            TemplateWeek(strengthDays(1), notes = "Woche 2: drei Sätze à 3"),
            TemplateWeek(strengthDays(2), notes = "Woche 3: 5, 3, 1"),
        ),
        optionalDeload = TemplateWeek(strengthDays(3, deload = true), isDeload = true, notes = "Woche 4: Deload, leicht"),
        notes = listOf(
            "Trainingsmaximum: etwa 90 % deines aktuellen 1RM (oder eines geschätzten 1RM aus einem sauberen 3–5er-Satz). Die Prozente in den Übungsnotizen beziehen sich darauf.",
            "Nach jedem Block das Trainingsmaximum erhöhen: Oberkörper +2,5 kg, Unterkörper +5 kg. Schaffst du im letzten Satz die Vorgabe nicht, bleibt es gleich.",
            "Zusatzübungen nutzen die Doppelte Progression.",
        ),
    )

    val ALL: List<ProgramTemplate> = listOf(fullBodyBeginner, upperLower, pushPullLegs, strengthBlock)

    fun byId(id: String): ProgramTemplate? = ALL.firstOrNull { it.id == id }
}
