package de.gymtracker.core.generator

import de.gymtracker.core.i18n.tr
import de.gymtracker.core.i18n.localDecimal
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.model.ProgramGoal
import de.gymtracker.core.model.ProgressionRule
import de.gymtracker.core.workout.NumberInput
import kotlin.math.roundToInt

/** Trainingserfahrung: steuert Split, Übungsauswahl, Volumen und Periodisierung. */
enum class Experience(val label: String, val description: String) {
    BEGINNER(tr("Anfänger", "Beginner"), tr("Weniger als ein Jahr regelmäßig trainiert", "Trained regularly for less than a year")),
    ADVANCED(tr("Fortgeschritten", "Advanced"), tr("Mindestens ein Jahr regelmäßig trainiert", "Trained regularly for at least a year")),
}

data class GeneratorInput(
    val goal: ProgramGoal,
    /** Trainingstage pro Woche, 2 bis 6. */
    val daysPerWeek: Int,
    /** Geplante Dauer pro Training in Minuten (inkl. Pausen, ohne Aufwärmen). */
    val sessionMinutes: Int,
    /** Wochen insgesamt, inklusive Deload-Woche. */
    val weeks: Int,
    /** Deload-Woche am Ende des Blocks; nur auf Wunsch. */
    val deload: Boolean = false,
    val focus: Set<Muscle> = emptySet(),
    val experience: Experience = Experience.ADVANCED,
) {
    val beginner: Boolean get() = experience == Experience.BEGINNER

    init {
        require(daysPerWeek in 2..6) { "daysPerWeek 2..6" }
        require(sessionMinutes in 30..150) { "sessionMinutes 30..150" }
        require(weeks in 1..12) { "weeks 1..12" }
        require(!deload || weeks >= 2) { "deload needs at least 2 weeks" }
    }
}

enum class SlotRole { MAIN, SECONDARY, ACCESSORY }

data class GeneratedExercise(
    val exerciseId: Long,
    val name: String,
    val pattern: MovementPattern,
    val role: SlotRole,
    val primary: List<Muscle>,
    val secondary: List<Muscle>,
    val sets: Int,
    val repsMin: Int,
    val repsMax: Int,
    val targetRir: Int,
    val restSeconds: Int,
    val rule: ProgressionRule,
)

data class GeneratedDay(val name: String, val exercises: List<GeneratedExercise>)
data class GeneratedWeek(val isDeload: Boolean, val days: List<GeneratedDay>)

data class GeneratedPlan(
    val name: String,
    val goal: ProgramGoal,
    val focus: Set<Muscle>,
    val splitName: String,
    val weeks: List<GeneratedWeek>,
    /** Harte Arbeitssätze je Muskel in Woche 1 (primär 1, sekundär 0,5). */
    val weeklySets: Map<Muscle, Double>,
    /** Begründung und Hinweise, deutsch, je Zeile ein Punkt. */
    val notes: List<String>,
)

/**
 * Regelbasierter Plan-Generator.
 *
 * 1. Split nach Trainingstagen (2–3 Ganzkörper, 4 Ober/Unter, 5 Ober/Unter + Push/Pull/Beine, 6 Push/Pull/Beine ×2).
 * 2. Je Tag Slots (Bewegungsmuster + Rolle). Übungen aus dem verfügbaren Equipment nach kuratierter Rangfolge;
 *    Hauptübungen dürfen sich in der Woche wiederholen, Nebenübungen wechseln nach Möglichkeit.
 * 3. Satzschema nach Ziel und Rolle, dann Zeitbudget je Training: zuerst Zubehör kürzen, dann streichen.
 * 4. Wochenvolumen je Muskel gegen Zielwerte auffüllen; Fokusmuskeln +50 % und zuerst.
 * 5. Wöchentliche Periodisierung: Kraft-Hauptübungen in Wellen (5–6 → 4–5 → 3–4 Wdh.), Muskelaufbau über sinkenden RIR,
 *    Fokus-Zubehör im letzten Block +1 Satz. Optional abschließende Deload-Woche (wird von der Progression umgesetzt).
 */
object PlanGenerator {

    private const val WORK_SECONDS_PER_SET = 40
    private const val WARMUP_SECONDS = 5 * 60
    private const val MAX_FILL_STEPS = 60
    private const val BEGINNER_MAX_EXERCISES = 6

    private data class Slot(val pattern: MovementPattern, val role: SlotRole, val prefer: List<String> = emptyList())
    private data class Template(val name: String, val slots: List<Slot>)

    /** Veränderbarer Zwischenstand eines Tages. */
    private class DayBuild(val name: String, val exercises: MutableList<GeneratedExercise>)

    /** Kennungen der Herstellergeräte aus `machines.json`. */
    private val DEVICE_PREFIXES = listOf("gym80-", "hoist-", "hammer-")

    fun generate(input: GeneratorInput, available: List<CandidateExercise>): GeneratedPlan {
        // Ein Plan nennt die allgemeine Übung, nie das Gerät eines Herstellers.
        val candidates = available.filterNot { c -> DEVICE_PREFIXES.any { c.externalId?.startsWith(it) == true } }
        val notes = mutableListOf<String>()
        val (splitName, templates) = if (input.beginner) beginnerSplit(input.daysPerWeek) else split(input.daysPerWeek, input.goal)
        val budget = input.sessionMinutes * 60 - WARMUP_SECONDS
        notes += tr("Split: $splitName, ${input.daysPerWeek} Trainingstage pro Woche.", "Split: $splitName, ${input.daysPerWeek} training days per week.")
        if (input.beginner) {
            notes += tr("Anfänger: einfache, gut geführte Übungen (Maschinen, Kabel, Kurzhanteln), weniger Übungen pro Training ", "Beginner: simple, well-guided exercises (machines, cables, dumbbells), fewer exercises per workout ") +
                tr("und etwas weniger Volumen. Die Technik lernen steht vor schweren Gewichten.", "and slightly less volume. Learning technique comes before heavy weights.")
        }

        // Übungsauswahl
        val usedInWeek = mutableMapOf<Long, Int>()
        val missing = linkedSetOf<MovementPattern>()
        val days = templates.map { t ->
            val day = DayBuild(t.name, mutableListOf())
            for (slot in t.slots) {
                val pick = pick(candidates, slot.pattern, slot.role, slot.prefer, day, usedInWeek, input.beginner)
                if (pick == null) { missing += slot.pattern; continue }
                usedInWeek[pick.id] = (usedInWeek[pick.id] ?: 0) + 1
                day.exercises += build(pick, slot.pattern, slot.role, input.goal, input.beginner)
            }
            day
        }
        if (missing.isNotEmpty()) {
            notes += tr("Ohne passendes Equipment im Gym ausgelassen: ", "Left out because of missing equipment in the gym: ") + missing.joinToString { it.label } + "."
        }

        // Zeitbudget
        val trimmed = days.sumOf { trimToBudget(it, budget, input.focus) }
        if (trimmed > 0) notes += tr("Für ~${input.sessionMinutes} min pro Training wurden $trimmed Sätze bzw. Übungen gekürzt.", "To fit ~${input.sessionMinutes} min per workout, $trimmed sets or exercises were cut.")

        // Volumen auffüllen
        fill(days, candidates, usedInWeek, input, budget, notes)

        // Reihenfolge: Haupt-, Neben-, Zusatzübungen
        days.forEach { d -> d.exercises.sortWith(compareBy { it.role.ordinal }) }

        // Periodisierung
        val trainingWeeks = if (input.deload) input.weeks - 1 else input.weeks
        val weeks = (0 until trainingWeeks).map { i -> periodize(days, i, trainingWeeks, input, budget) }.toMutableList()
        if (input.deload) weeks += GeneratedWeek(true, weeks.first().days)
        if (input.weeks > 1) notes += periodizationNote(input, trainingWeeks)

        val weeklySets = volume(days.flatMap { it.exercises })
        input.focus.sortedBy { it.ordinal }.forEach { m ->
            val target = target(m, input)
            notes += tr("Fokus ${m.label}: Ziel ${fmt(target)} Sätze/Woche, geplant ${fmt(weeklySets[m] ?: 0.0)}.", "Focus ${m.label}: target ${fmt(target)} sets/week, planned ${fmt(weeklySets[m] ?: 0.0)}.")
        }
        val mains = days.flatMap { it.exercises }.filter { it.role == SlotRole.MAIN }.map { it.name }.distinct()
        if (mains.isNotEmpty()) notes += tr("Hauptübungen: ", "Main exercises: ") + mains.joinToString() + "."

        val level = if (input.beginner) " · ${Experience.BEGINNER.label}" else ""
        val name = tr("$splitName · ${input.goal.label}$level · ${input.daysPerWeek}×/Woche", "$splitName · ${input.goal.label}$level · ${input.daysPerWeek}×/week")
        return GeneratedPlan(
            name = name,
            goal = input.goal,
            focus = input.focus,
            splitName = splitName,
            weeks = weeks,
            weeklySets = weeklySets,
            notes = notes,
        )
    }

    // Split-Vorlagen

    private fun split(days: Int, goal: ProgramGoal): Pair<String, List<Template>> {
        val heavyHinge = if (goal == ProgramGoal.HYPERTROPHY) emptyList() else PatternCatalog.strengthHinge
        fun s(p: MovementPattern, r: SlotRole, prefer: List<String> = emptyList()) = Slot(p, r, prefer)
        val m = SlotRole.MAIN
        val sec = SlotRole.SECONDARY
        val a = SlotRole.ACCESSORY
        val fullA = listOf(s(MovementPattern.SQUAT, m), s(MovementPattern.HORIZONTAL_PUSH, m), s(MovementPattern.HORIZONTAL_PULL, sec),
            s(MovementPattern.HAM_CURL, a), s(MovementPattern.SIDE_DELT, a), s(MovementPattern.BICEPS, a))
        val fullB = listOf(s(MovementPattern.HINGE, m, heavyHinge), s(MovementPattern.VERTICAL_PUSH, m), s(MovementPattern.VERTICAL_PULL, sec),
            s(MovementPattern.SINGLE_LEG, a), s(MovementPattern.TRICEPS, a), s(MovementPattern.ABS, a))
        val fullC = listOf(s(MovementPattern.SQUAT, sec), s(MovementPattern.INCLINE_PUSH, sec), s(MovementPattern.VERTICAL_PULL, sec),
            s(MovementPattern.HAM_CURL, a), s(MovementPattern.REAR_DELT, a), s(MovementPattern.CALVES, a))
        val upperA = listOf(s(MovementPattern.HORIZONTAL_PUSH, m), s(MovementPattern.HORIZONTAL_PULL, m), s(MovementPattern.VERTICAL_PULL, sec),
            s(MovementPattern.SIDE_DELT, a), s(MovementPattern.BICEPS, a), s(MovementPattern.TRICEPS, a))
        val upperB = listOf(s(MovementPattern.VERTICAL_PUSH, m), s(MovementPattern.VERTICAL_PULL, m), s(MovementPattern.INCLINE_PUSH, sec),
            s(MovementPattern.HORIZONTAL_PULL, sec), s(MovementPattern.REAR_DELT, a), s(MovementPattern.CHEST_ISO, a),
            s(MovementPattern.BICEPS, a), s(MovementPattern.TRICEPS, a))
        val lowerA = listOf(s(MovementPattern.SQUAT, m), s(MovementPattern.HINGE, sec), s(MovementPattern.QUAD_ISO, a),
            s(MovementPattern.HAM_CURL, a), s(MovementPattern.CALVES, a), s(MovementPattern.ABS, a))
        val lowerB = listOf(s(MovementPattern.HINGE, m, heavyHinge), s(MovementPattern.SQUAT, sec), s(MovementPattern.SINGLE_LEG, a),
            s(MovementPattern.HAM_CURL, a), s(MovementPattern.CALVES, a), s(MovementPattern.ABS, a))
        val push = listOf(s(MovementPattern.HORIZONTAL_PUSH, m), s(MovementPattern.VERTICAL_PUSH, sec), s(MovementPattern.INCLINE_PUSH, sec),
            s(MovementPattern.CHEST_ISO, a), s(MovementPattern.SIDE_DELT, a), s(MovementPattern.TRICEPS, a))
        val pull = listOf(s(MovementPattern.VERTICAL_PULL, m), s(MovementPattern.HORIZONTAL_PULL, m), s(MovementPattern.REAR_DELT, a),
            s(MovementPattern.BICEPS, a), s(MovementPattern.BICEPS, a), s(MovementPattern.TRAPS, a))
        val legs = listOf(s(MovementPattern.SQUAT, m), s(MovementPattern.HINGE, sec, heavyHinge), s(MovementPattern.SINGLE_LEG, a),
            s(MovementPattern.HAM_CURL, a), s(MovementPattern.QUAD_ISO, a), s(MovementPattern.CALVES, a))
        return when (days) {
            2 -> tr("Ganzkörper A/B", "Full body A/B") to listOf(Template(tr("Ganzkörper A", "Full body A"), fullA), Template(tr("Ganzkörper B", "Full body B"), fullB))
            3 -> tr("Ganzkörper A/B/C", "Full body A/B/C") to listOf(Template(tr("Ganzkörper A", "Full body A"), fullA), Template(tr("Ganzkörper B", "Full body B"), fullB), Template(tr("Ganzkörper C", "Full body C"), fullC))
            4 -> tr("Oberkörper/Unterkörper", "Upper/Lower") to listOf(
                Template(tr("Oberkörper A", "Upper A"), upperA), Template(tr("Unterkörper A", "Lower A"), lowerA),
                Template(tr("Oberkörper B", "Upper B"), upperB), Template(tr("Unterkörper B", "Lower B"), lowerB),
            )
            5 -> tr("Ober/Unter + Push/Pull/Beine", "Upper/Lower + Push/Pull/Legs") to listOf(
                Template(tr("Oberkörper", "Upper"), upperA), Template(tr("Unterkörper", "Lower"), lowerA),
                Template("Push", push), Template("Pull", pull), Template(tr("Beine", "Legs"), legs),
            )
            else -> tr("Push/Pull/Beine ×2", "Push/Pull/Legs ×2") to listOf(
                Template("Push A", push), Template("Pull A", pull), Template(tr("Beine A", "Legs A"), legs),
                Template("Push B", push), Template("Pull B", pull), Template(tr("Beine B", "Legs B"), legs),
            )
        }
    }

    /**
     * Anfänger: Ganzkörper bis 3 Tage, ab 4 Tagen Ober/Unter im Wechsel. Höchstens 5 Übungen pro Tag,
     * keine einbeinigen Übungen und kein schweres Kreuzheben.
     */
    private fun beginnerSplit(days: Int): Pair<String, List<Template>> {
        val m = SlotRole.MAIN
        val sec = SlotRole.SECONDARY
        val a = SlotRole.ACCESSORY
        fun s(p: MovementPattern, r: SlotRole) = Slot(p, r)
        val fullA = listOf(s(MovementPattern.SQUAT, m), s(MovementPattern.HORIZONTAL_PUSH, m), s(MovementPattern.VERTICAL_PULL, sec),
            s(MovementPattern.HAM_CURL, a), s(MovementPattern.BICEPS, a))
        val fullB = listOf(s(MovementPattern.HINGE, m), s(MovementPattern.VERTICAL_PUSH, m), s(MovementPattern.HORIZONTAL_PULL, sec),
            s(MovementPattern.QUAD_ISO, a), s(MovementPattern.TRICEPS, a))
        val fullC = listOf(s(MovementPattern.SQUAT, m), s(MovementPattern.INCLINE_PUSH, sec), s(MovementPattern.HORIZONTAL_PULL, sec),
            s(MovementPattern.SIDE_DELT, a), s(MovementPattern.ABS, a))
        val upperA = listOf(s(MovementPattern.HORIZONTAL_PUSH, m), s(MovementPattern.VERTICAL_PULL, m), s(MovementPattern.VERTICAL_PUSH, sec),
            s(MovementPattern.HORIZONTAL_PULL, sec), s(MovementPattern.BICEPS, a))
        val upperB = listOf(s(MovementPattern.INCLINE_PUSH, m), s(MovementPattern.HORIZONTAL_PULL, m), s(MovementPattern.SIDE_DELT, a),
            s(MovementPattern.CHEST_ISO, a), s(MovementPattern.TRICEPS, a))
        val lowerA = listOf(s(MovementPattern.SQUAT, m), s(MovementPattern.HAM_CURL, sec), s(MovementPattern.QUAD_ISO, a),
            s(MovementPattern.CALVES, a), s(MovementPattern.ABS, a))
        val lowerB = listOf(s(MovementPattern.HINGE, m), s(MovementPattern.SQUAT, sec), s(MovementPattern.HAM_CURL, a),
            s(MovementPattern.CALVES, a), s(MovementPattern.ABS, a))
        return when (days) {
            2 -> tr("Ganzkörper A/B", "Full body A/B") to listOf(Template(tr("Ganzkörper A", "Full body A"), fullA), Template(tr("Ganzkörper B", "Full body B"), fullB))
            3 -> tr("Ganzkörper A/B/C", "Full body A/B/C") to listOf(Template(tr("Ganzkörper A", "Full body A"), fullA), Template(tr("Ganzkörper B", "Full body B"), fullB), Template(tr("Ganzkörper C", "Full body C"), fullC))
            else -> {
                val cycle = listOf(Template(tr("Oberkörper A", "Upper A"), upperA), Template(tr("Unterkörper A", "Lower A"), lowerA),
                    Template(tr("Oberkörper B", "Upper B"), upperB), Template(tr("Unterkörper B", "Lower B"), lowerB))
                tr("Oberkörper/Unterkörper", "Upper/Lower") to List(days) { i ->
                    val t = cycle[i % 4]
                    if (i < 4) t else t.copy(name = t.name.dropLast(1) + "C")
                }
            }
        }
    }

    // Auswahl

    private fun pick(
        candidates: List<CandidateExercise>,
        pattern: MovementPattern,
        role: SlotRole,
        prefer: List<String>,
        day: DayBuild,
        usedInWeek: Map<Long, Int>,
        beginner: Boolean = false,
    ): CandidateExercise? {
        val inDay = day.exercises.map { it.exerciseId }.toSet()
        if (beginner) {
            // Anfänger: zuerst die einfachen Übungen des Musters, komplexe nur, wenn das Gym nichts anderes hat.
            val simple = candidates.filter { PatternCatalog.isBeginnerFriendly(it) }
            val p = pick(simple, pattern, role, PatternCatalog.beginnerPreferred[pattern].orEmpty(), day, usedInWeek, false)
            if (p != null) return p
        }
        val ranked = candidates.mapNotNull { c -> PatternCatalog.score(c, pattern, prefer)?.let { c to it } }
            .filter { it.first.id !in inDay }
            .sortedWith(compareByDescending<Pair<CandidateExercise, Int>> { it.second }.thenBy { it.first.id })
            .map { it.first }
        if (ranked.isEmpty()) return null
        // Hauptübungen: immer die beste (Wiederholung über die Woche ist gewollt).
        if (role == SlotRole.MAIN) return ranked.first()
        // Sonst Abwechslung, aber nur unter gleichwertigen Übungen: Ist die beste kuratiert, kommen nur kuratierte in Frage.
        val best = PatternCatalog.score(ranked.first(), pattern, prefer)!!
        val floor = if (best >= 900) 900 else best - 100
        val good = ranked.filter { (PatternCatalog.score(it, pattern, prefer) ?: 0) >= floor }
        val minUse = good.minOf { usedInWeek[it.id] ?: 0 }
        return good.first { (usedInWeek[it.id] ?: 0) == minUse }
    }

    private data class Scheme(val sets: Int, val min: Int, val max: Int, val rir: Int, val rest: Int, val rule: ProgressionRule)

    private fun scheme(goal: ProgramGoal, role: SlotRole, pattern: MovementPattern, beginner: Boolean = false): Scheme {
        val shortRest = pattern == MovementPattern.ABS || pattern == MovementPattern.CALVES
        val s = if (beginner) {
            // Anfänger: moderate Wiederholungen, etwas Abstand zum Muskelversagen, Doppelte Progression für alles.
            when (role) {
                SlotRole.MAIN -> if (goal == ProgramGoal.HYPERTROPHY) Scheme(3, 8, 12, 2, 120, ProgressionRule.DOUBLE_PROGRESSION)
                    else Scheme(3, 6, 10, 2, 150, ProgressionRule.DOUBLE_PROGRESSION)
                SlotRole.SECONDARY -> Scheme(3, 8, 12, 2, 120, ProgressionRule.DOUBLE_PROGRESSION)
                SlotRole.ACCESSORY -> Scheme(2, 10, 15, 2, 90, ProgressionRule.DOUBLE_PROGRESSION)
            }
        } else when (goal) {
            ProgramGoal.STRENGTH -> when (role) {
                SlotRole.MAIN -> Scheme(4, 4, 6, 2, 180, ProgressionRule.LINEAR)
                SlotRole.SECONDARY -> Scheme(3, 6, 8, 2, 150, ProgressionRule.DOUBLE_PROGRESSION)
                SlotRole.ACCESSORY -> Scheme(3, 8, 12, 2, 90, ProgressionRule.DOUBLE_PROGRESSION)
            }
            ProgramGoal.HYPERTROPHY -> when (role) {
                SlotRole.MAIN -> Scheme(3, 6, 10, 2, 150, ProgressionRule.DOUBLE_PROGRESSION)
                SlotRole.SECONDARY -> Scheme(3, 8, 12, 2, 120, ProgressionRule.DOUBLE_PROGRESSION)
                SlotRole.ACCESSORY -> Scheme(3, 10, 15, 1, 90, ProgressionRule.DOUBLE_PROGRESSION)
            }
            ProgramGoal.POWERBUILDING -> when (role) {
                SlotRole.MAIN -> Scheme(4, 3, 6, 2, 180, ProgressionRule.LINEAR)
                SlotRole.SECONDARY -> Scheme(3, 6, 10, 2, 120, ProgressionRule.DOUBLE_PROGRESSION)
                SlotRole.ACCESSORY -> Scheme(3, 10, 15, 1, 90, ProgressionRule.DOUBLE_PROGRESSION)
            }
        }
        return if (shortRest && role == SlotRole.ACCESSORY) s.copy(rest = 60) else s
    }

    private fun build(c: CandidateExercise, pattern: MovementPattern, role: SlotRole, goal: ProgramGoal, beginner: Boolean = false): GeneratedExercise {
        val s = scheme(goal, role, pattern, beginner)
        return GeneratedExercise(c.id, c.name, pattern, role, c.primary, c.secondary, s.sets, s.min, s.max, s.rir, s.rest, s.rule)
    }

    // Zeitbudget

    private fun cost(e: GeneratedExercise) = e.sets * (e.restSeconds + WORK_SECONDS_PER_SET)
    private fun cost(d: DayBuild) = d.exercises.sumOf(::cost)
    private fun setCost(e: GeneratedExercise) = e.restSeconds + WORK_SECONDS_PER_SET

    private fun touchesFocus(e: GeneratedExercise, focus: Set<Muscle>) = e.primary.any { it in focus }

    /** Kürzt einen Tag auf das Zeitbudget. Rückgabe: Anzahl Kürzungen. */
    private fun trimToBudget(day: DayBuild, budget: Int, focus: Set<Muscle>): Int {
        var steps = 0
        fun over() = cost(day) > budget
        fun reduce(filter: (GeneratedExercise) -> Boolean, minSets: Int): Boolean {
            val i = day.exercises.indices.filter { filter(day.exercises[it]) && day.exercises[it].sets > minSets }
                .maxByOrNull { day.exercises[it].sets * 100 + it } ?: return false
            day.exercises[i] = day.exercises[i].copy(sets = day.exercises[i].sets - 1)
            return true
        }
        fun drop(filter: (GeneratedExercise) -> Boolean): Boolean {
            val i = day.exercises.indexOfLast(filter).takeIf { it >= 0 } ?: return false
            day.exercises.removeAt(i)
            return true
        }
        val acc = { e: GeneratedExercise -> e.role == SlotRole.ACCESSORY }
        val accNonFocus = { e: GeneratedExercise -> acc(e) && !touchesFocus(e, focus) }
        val steps0 = listOf<() -> Boolean>(
            { reduce(accNonFocus, 2) },
            { drop(accNonFocus) },
            { reduce({ it.role == SlotRole.SECONDARY }, 2) },
            { reduce(acc, 2) },
            { drop({ it.role == SlotRole.SECONDARY && !touchesFocus(it, focus) }) },
            { drop(acc) },
            { reduce({ it.role == SlotRole.MAIN }, 3) },
            { drop({ it.role == SlotRole.SECONDARY }) },
        )
        while (over()) {
            if (steps0.none { it() }) break
            steps++
        }
        return steps
    }

    // Volumen

    private val hypertrophyBaseline: Map<Muscle, Double> = mapOf(
        Muscle.CHEST to 10.0, Muscle.LATS to 8.0, Muscle.UPPER_BACK to 8.0, Muscle.QUADS to 10.0,
        Muscle.HAMSTRINGS to 8.0, Muscle.GLUTES to 6.0, Muscle.SIDE_DELTS to 8.0, Muscle.REAR_DELTS to 6.0,
        Muscle.BICEPS to 6.0, Muscle.TRICEPS to 6.0, Muscle.CALVES to 6.0, Muscle.ABS to 4.0,
    )

    /** Ziel-Arbeitssätze pro Woche. Fokus: +50 % (mindestens 6 Grundwert). Kraft: nur Fokusmuskeln haben ein Ziel. */
    fun target(m: Muscle, input: GeneratorInput): Double {
        val base = hypertrophyBaseline[m] ?: 0.0
        val focused = m in input.focus
        if (input.beginner) {
            // Anfänger wachsen schon mit wenig Volumen; Fokus nur leicht anheben.
            return when (input.goal) {
                ProgramGoal.STRENGTH -> if (focused) 6.0 else 0.0
                else -> if (focused) maxOf(base, 6.0) else base * 0.7
            }
        }
        return when (input.goal) {
            ProgramGoal.HYPERTROPHY -> if (focused) maxOf(base, 6.0) * 1.5 else base
            ProgramGoal.POWERBUILDING -> if (focused) maxOf(base, 6.0) * 1.5 else base * 0.8
            ProgramGoal.STRENGTH -> if (focused) maxOf(base, 6.0) else 0.0
        }
    }

    fun volume(exercises: List<GeneratedExercise>): Map<Muscle, Double> {
        val v = mutableMapOf<Muscle, Double>()
        for (e in exercises) {
            e.primary.distinct().forEach { v[it] = (v[it] ?: 0.0) + e.sets }
            (e.secondary.distinct() - e.primary.toSet()).forEach { v[it] = (v[it] ?: 0.0) + e.sets * 0.5 }
        }
        return v
    }

    private fun fill(
        days: List<DayBuild>,
        candidates: List<CandidateExercise>,
        usedInWeek: MutableMap<Long, Int>,
        input: GeneratorInput,
        budget: Int,
        notes: MutableList<String>,
    ) {
        val order = input.focus.sortedBy { it.ordinal } + Muscle.entries.filter { it !in input.focus }
        val short = mutableListOf<Muscle>()
        for (m in order) {
            val target = target(m, input)
            if (target <= 0) continue
            var steps = 0
            while (volume(days.flatMap { it.exercises })[m].orZero() < target - 0.25 && steps++ < MAX_FILL_STEPS) {
                if (!addSet(days, m, budget, if (input.beginner) 3 else 4) && !addSlot(days, m, candidates, usedInWeek, input.goal, budget, input.beginner)) {
                    if (m in input.focus) short += m
                    break
                }
            }
        }
        if (short.isNotEmpty()) {
            notes += tr("Zeitbudget reicht nicht für das volle Fokusvolumen: ", "Time budget is not enough for the full focus volume: ") + short.joinToString { it.label } +
                tr(". Mehr Trainingstage oder längere Einheiten helfen.", ". More training days or longer sessions help.")
        }
    }

    /** +1 Satz auf eine vorhandene Neben-/Zusatzübung mit dem Muskel als Hauptmuskel (höchstens 4 Sätze). */
    private fun addSet(days: List<DayBuild>, m: Muscle, budget: Int, maxSets: Int = 4): Boolean {
        val options = days.flatMap { d -> d.exercises.indices.map { d to it } }.filter { (d, i) ->
            val e = d.exercises[i]
            e.role != SlotRole.MAIN && m in e.primary && e.sets < maxSets && cost(d) + setCost(e) <= budget
        }
        val (d, i) = options.minByOrNull { (d, i) -> d.exercises[i].sets * 100_000 + cost(d) } ?: return false
        d.exercises[i] = d.exercises[i].copy(sets = d.exercises[i].sets + 1)
        return true
    }

    /** Neue Zusatzübung für den Muskel an dem Tag mit der meisten freien Zeit, der das Muster noch nicht hat. */
    private fun addSlot(
        days: List<DayBuild>, m: Muscle, candidates: List<CandidateExercise>,
        usedInWeek: MutableMap<Long, Int>, goal: ProgramGoal, budget: Int, beginner: Boolean = false,
    ): Boolean {
        if (beginner && days.any { d -> d.exercises.size >= BEGINNER_MAX_EXERCISES } &&
            days.all { d -> d.exercises.size >= BEGINNER_MAX_EXERCISES }) return false
        val pattern = PatternCatalog.focusPattern(m) ?: return false
        val probe = scheme(goal, SlotRole.ACCESSORY, pattern, beginner)
        val need = 2 * (probe.rest + WORK_SECONDS_PER_SET)
        // Bevorzugt ein Tag, der dieselbe Körperregion schon trainiert (Brust-Zubehör nicht an den Beintag), dann die meiste freie Zeit.
        val day = days.filter { d ->
            d.exercises.none { it.pattern == pattern } && budget - cost(d) >= need &&
                (!beginner || d.exercises.size < BEGINNER_MAX_EXERCISES)
        }
            .maxWithOrNull(
                compareBy<DayBuild> { d -> d.exercises.any { e -> e.primary.any { it.region == m.region } } }
                    .thenBy { budget - cost(it) },
            ) ?: return false
        val pick = pick(candidates.filter { m in it.primary }, pattern, SlotRole.ACCESSORY, emptyList(), day, usedInWeek, beginner) ?: return false
        usedInWeek[pick.id] = (usedInWeek[pick.id] ?: 0) + 1
        val e = build(pick, pattern, SlotRole.ACCESSORY, goal, beginner)
        val fits = ((budget - cost(day)) / setCost(e)).coerceAtMost(e.sets)
        day.exercises += e.copy(sets = fits)
        return true
    }

    // Periodisierung

    private data class Stage(val min: Int, val max: Int, val rir: Int)
    private val strengthWave = listOf(Stage(5, 6, 3), Stage(4, 5, 2), Stage(3, 4, 1))

    private fun stageIndex(week: Int, trainingWeeks: Int): Int =
        if (trainingWeeks <= 1) 0 else (week * 2.0 / (trainingWeeks - 1)).roundToInt().coerceIn(0, 2)

    private fun periodize(days: List<DayBuild>, week: Int, trainingWeeks: Int, input: GeneratorInput, budget: Int): GeneratedWeek {
        // Eine einzelne Woche ist ein Plan ohne Periodisierung: das Grundschema bleibt, wie es ist.
        if (input.weeks == 1) return GeneratedWeek(false, days.map { GeneratedDay(it.name, it.exercises.toList()) })
        val stage = stageIndex(week, trainingWeeks)
        return GeneratedWeek(false, days.map { d ->
            var dayCost = cost(d)
            GeneratedDay(d.name, d.exercises.map { e ->
                val wave = e.role == SlotRole.MAIN && input.goal != ProgramGoal.HYPERTROPHY && !input.beginner
                when {
                    // Anfänger: gleiches Schema, Fortschritt kommt über Gewicht und Wiederholungen; erst im letzten Drittel RIR 1.
                    input.beginner -> e.copy(targetRir = if (stage == 2) 1 else e.targetRir)
                    wave -> strengthWave[stage].let { st -> e.copy(repsMin = st.min, repsMax = st.max, targetRir = st.rir) }
                    input.goal == ProgramGoal.STRENGTH -> e.copy(targetRir = (e.targetRir + 1 - stage).coerceIn(1, 3))
                    else -> {
                        // Muskelaufbau: RIR sinkt über den Block (z. B. 3 → 2 → 1 bzw. 2 → 1 → 0), Fokus-Zubehör im letzten Block +1 Satz.
                        val rir = (e.targetRir + 1 - stage).coerceAtLeast(0)
                        val extra = stage == 2 && e.role == SlotRole.ACCESSORY && touchesFocus(e, input.focus) &&
                            e.sets < 5 && dayCost + setCost(e) <= budget
                        if (extra) dayCost += setCost(e)
                        e.copy(targetRir = rir, sets = e.sets + if (extra) 1 else 0)
                    }
                }
            })
        })
    }

    private fun periodizationNote(input: GeneratorInput, trainingWeeks: Int): String {
        val core = if (input.beginner) {
            tr("Periodisierung: gleichbleibendes Schema mit Doppelter Progression. Erst die Wiederholungen bis zum oberen Ende steigern, dann das Gewicht. RIR 2, im letzten Abschnitt RIR 1.", "Periodization: constant scheme with double progression. First raise the reps to the top of the range, then the weight. RIR 2, RIR 1 in the last section.")
        } else when (input.goal) {
            ProgramGoal.STRENGTH, ProgramGoal.POWERBUILDING ->
                tr("Periodisierung: Hauptübungen in Wellen von 5–6 über 4–5 zu 3–4 Wdh. bei sinkendem RIR (3 → 1); das Gewicht steigt über die Progression.", "Periodization: main lifts in waves of 5–6 over 4–5 to 3–4 reps with falling RIR (3 → 1); the weight rises through progression.")
            ProgramGoal.HYPERTROPHY ->
                tr("Periodisierung: Anstrengung steigt über den Block (RIR 3 → 1 bei Grundübungen, 2 → 0 bei Isolationsübungen), Fokus-Zubehör bekommt im letzten Abschnitt einen Satz mehr.", "Periodization: effort rises over the block (RIR 3 → 1 for compound lifts, 2 → 0 for isolation exercises), focus accessories get one more set in the last section.")
        }
        val pb = if (input.goal == ProgramGoal.POWERBUILDING && !input.beginner) tr(" Neben- und Zusatzübungen folgen dem Muskelaufbau-Schema.", " Secondary and accessory exercises follow the hypertrophy scheme.") else ""
        val dl = if (input.deload) tr(" Woche ${trainingWeeks + 1} ist eine Deload-Woche (weniger Gewicht, halbe Sätze).", " Week ${trainingWeeks + 1} is a deload week (less weight, half the sets).") else ""
        return core + pb + tr(" $trainingWeeks Trainingswochen.", " $trainingWeeks training weeks.") + dl
    }

    private fun Double?.orZero() = this ?: 0.0
    private fun fmt(v: Double) = NumberInput.formatWeight(v).localDecimal()
}
